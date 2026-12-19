package com.example.bouquet.inventory.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.bouquet.bootstrap.DatabaseFile;
import com.example.bouquet.bootstrap.DatabaseSchema;
import com.example.bouquet.inventory.domain.ArrivalPlan;
import com.example.bouquet.inventory.domain.ArrivalPlanRepository;
import com.example.bouquet.inventory.domain.PlannedArrival;
import com.zaxxer.hikari.HikariDataSource;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Tag("u2")
@DisplayName("入荷予定の保存")
class ArrivalPlanRepositoryTest {

  private static final String ROSE = "m-rose";
  private static final OffsetDateTime NOON = OffsetDateTime.parse("2026-12-19T12:00:00+09:00");
  private static final LocalDate TODAY = LocalDate.parse("2026-12-19");

  @TempDir Path varDir;

  private HikariDataSource dataSource;
  private ArrivalPlanRepository plans;
  private TransactionTemplate unit;

  @BeforeEach
  void open() {
    reopen();
    new DatabaseSchema(JdbcClient.create(dataSource)).prepare();
  }

  @AfterEach
  void close() {
    dataSource.close();
  }

  @Test
  @DisplayName("初めての入荷予定を足すと、ファイルを開き直しても同じ内容で読める。1 行もない記録も残る")
  void keepsFirstPlanAfterReopen() {
    ArrivalPlan first = plan(1, row("a", 2, 30), row("b", 0, 20));
    ArrivalPlan empty = new ArrivalPlan("m-lily", List.of(), NOON, 1);

    assertThat(plans.replace(first)).isTrue();
    assertThat(plans.replace(empty)).isTrue();

    dataSource.close();
    reopen();
    assertThat(plans.find(ROSE)).contains(first);
    assertThat(plans.find("m-lily")).contains(empty);
    assertThat(plans.find("ほかの花材")).isEmpty();
    assertThat(plans.findAll()).containsExactlyInAnyOrder(first, empty);
  }

  @Test
  @DisplayName("日の早い順に読む。同じ日の行は別々に残り、前の行を直したあとも、足した順に並ぶ（BR10.2、W10）")
  void keepsAddedOrderWithinSameDay() {
    plans.replace(plan(1, row("z", 2, 1), row("y", 2, 2), row("x", 3, 3)));

    plans.replace(plan(2, row("w", 2, 4), row("x", 2, 3), row("y", 2, 2), row("z", 2, 10)));

    assertThat(plans.find(ROSE).orElseThrow().arrivals())
        .containsExactly(row("z", 2, 10), row("y", 2, 2), row("x", 2, 3), row("w", 2, 4));
  }

  @Test
  @DisplayName("置き換えると、番号を変えずに直し、送らなかった行を消し、新しい行を足す。ほかの花材は変わらない（BR10.3）")
  void replacesRows() {
    ArrivalPlan other = new ArrivalPlan("m-tulip", List.of(row("t", 1, 7)), NOON, 1);
    plans.replace(other);
    plans.replace(plan(1, row("a", 0, 20), row("b", 2, 30)));
    ArrivalPlan second = plan(2, row("b", 3, 25), row("c", 4, 5));

    assertThat(plans.replace(second)).isTrue();
    assertThat(plans.find(ROSE)).contains(second);

    ArrivalPlan none = plan(3);
    assertThat(plans.replace(none)).isTrue();
    assertThat(plans.find(ROSE)).contains(none);
    assertThat(plans.find("m-tulip")).contains(other);
  }

  @Test
  @DisplayName("版の番号が違えば、書き換えない（BR12.1）")
  void refusesWrongVersion() {
    ArrivalPlan first = plan(1, row("a", 0, 20));
    assertThat(plans.replace(plan(2, row("a", 0, 1)))).isFalse();
    assertThat(plans.find(ROSE)).isEmpty();
    plans.replace(first);

    assertThat(plans.replace(plan(1, row("a", 0, 2)))).isFalse();
    assertThat(plans.replace(plan(3, row("a", 0, 3)))).isFalse();

    assertThat(plans.find(ROSE)).contains(first);
  }

  @Test
  @DisplayName("行の途中で失敗したら、前の入荷予定がそのまま残る（NFR3.6）")
  void keepsPreviousPlanWhenRowFails() {
    ArrivalPlan first = plan(1, row("a", 0, 20), row("b", 1, 30));
    plans.replace(first);
    plans.replace(new ArrivalPlan("m-tulip", List.of(row("t", 1, 7)), NOON, 1));
    // ほかの花材で使っている番号は、足せない
    ArrivalPlan broken = plan(2, row("a", 0, 99), row("t", 1, 1));

    assertThatThrownBy(() -> unit.executeWithoutResult(_ -> plans.replace(broken)))
        .isInstanceOf(DataIntegrityViolationException.class);

    assertThat(plans.find(ROSE)).contains(first);
    assertThat(plans.find("m-tulip").orElseThrow().arrivals()).containsExactly(row("t", 1, 7));
  }

  @Test
  @DisplayName("2 人が同時に保存すると、初めての記録でも置き換えでも、20 回とも、成功は 1 件だけ（NFR4.2）")
  void acceptsOnlyOneOfTwoSimultaneousSaves() throws Exception {
    for (int time = 0; time < 20; time++) {
      String materialId = "m-" + time;
      for (int version = 1; version <= 2; version++) {
        ArrivalPlan mine = planOf(materialId, version, row(time + "-mine", 0, 10));
        ArrivalPlan yours = planOf(materialId, version, row(time + "-yours", 1, 20));

        List<Boolean> saved = saveTogether(mine, yours);

        assertThat(saved).containsExactlyInAnyOrder(true, false);
        assertThat(plans.find(materialId)).contains(saved.get(0) ? mine : yours);
      }
    }
  }

  @Test
  @DisplayName("押さえて読んだ入荷予定は、ほかの人が押さえられない。待つのは 3 秒より短い（RD9）")
  void locksPlanWhileReading() {
    ArrivalPlan first = plan(1, row("a", 0, 20));
    plans.replace(first);

    unit.executeWithoutResult(_ -> {
      assertThat(plans.findForUpdate(ROSE)).contains(first);
      assertThat(plans.findForUpdate("ほかの花材")).isEmpty();
      CompletableFuture<Throwable> other =
          CompletableFuture.supplyAsync(() -> unit.execute(_ -> plans.findForUpdate(ROSE)))
              .handle((_, failure) -> failure.getCause());

      assertThat(other.orTimeout(2_500, TimeUnit.MILLISECONDS).join())
          .isInstanceOf(DataAccessException.class);
    });
  }

  private List<Boolean> saveTogether(ArrivalPlan... candidates) throws Exception {
    CyclicBarrier start = new CyclicBarrier(candidates.length);
    List<Callable<Boolean>> saves = new ArrayList<>();
    for (ArrivalPlan candidate : candidates) {
      saves.add(() -> {
        start.await();
        return unit.execute(_ -> plans.replace(candidate));
      });
    }
    List<Boolean> results = new ArrayList<>();
    try (ExecutorService people = Executors.newFixedThreadPool(candidates.length)) {
      for (Future<Boolean> save : people.invokeAll(saves)) {
        results.add(save.get());
      }
    }
    return results;
  }

  private static ArrivalPlan plan(int version, PlannedArrival... rows) {
    return planOf(ROSE, version, rows);
  }

  private static ArrivalPlan planOf(String materialId, int version, PlannedArrival... rows) {
    return new ArrivalPlan(materialId, List.of(rows), NOON.plusMinutes(version), version);
  }

  private static PlannedArrival row(String arrivalId, int daysLater, int quantity) {
    return new PlannedArrival(arrivalId, TODAY.plusDays(daysLater), quantity);
  }

  private void reopen() {
    dataSource = DatabaseFile.dataSource(varDir);
    plans = new JdbcArrivalPlanRepository(JdbcClient.create(dataSource));
    unit = new TransactionTemplate(new JdbcTransactionManager(dataSource));
  }
}
