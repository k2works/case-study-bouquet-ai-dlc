package com.example.bouquet.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.bouquet.inventory.application.ArrivalInput;
import com.example.bouquet.inventory.application.ArrivalPlanSaveResult;
import com.example.bouquet.inventory.application.ArrivalPlanView;
import com.example.bouquet.inventory.application.Inventory;
import com.example.bouquet.inventory.application.LotInput;
import com.example.bouquet.inventory.application.ReceiptInput;
import com.example.bouquet.inventory.application.ReceiveArrivalResult;
import com.example.bouquet.inventory.application.StockSaveResult;
import com.example.bouquet.inventory.application.StockView;
import com.zaxxer.hikari.HikariDataSource;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import javax.sql.DataSource;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** 本物のアプリの組み立てで、「入荷した」のひとまとまりの保存（RD9）を確かめる。 */
@Tag("u2")
@DisplayName("「入荷した」の保存")
class ReceiveArrivalSavingTest extends EntryTestApp {

  private static final int TIMES = 20;
  private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-19T08:50:00+09:00");
  private static final OffsetDateTime YESTERDAY = NOW.minusDays(1);

  @Autowired Inventory inventory;
  @Autowired DataSource dataSource;
  @Autowired PlatformTransactionManager transactions;

  @Test
  @DisplayName("在庫に足したあとで保存先が失敗したら、在庫も入荷予定も前のまま残る（BR11.1、NFR3.5）")
  void keepsBothOnFault() {
    Opened opened = open("移す途中で失敗する花材", "15", "13");

    // 残る予定の 13 本を書くところで断られる。在庫には、その前に足している
    whileRejecting13(
        "planned_arrival",
        "quantity",
        () ->
            assertThatThrownBy(() -> receive(opened))
                .isInstanceOf(DataIntegrityViolationException.class));

    assertThat(inventory.getStock(opened.materialId())).contains(opened.stock());
    assertThat(inventory.getArrivalPlan(opened.materialId())).isEqualTo(opened.plan());
    assertThat(receive(opened)).isInstanceOf(ReceiveArrivalResult.Received.class);
  }

  @Test
  @DisplayName("同じ予定を 2 人が同時に移すと、20 回とも、在庫に足すのは 1 回だけ（BR11.7、NFR3.7）")
  void addsOnlyOnce() throws Exception {
    for (int time = 0; time < TIMES; time++) {
      Opened opened = open("2 人が移す花材 " + time, "15");

      List<Object> results = together(() -> receive(opened), () -> receive(opened));

      assertThat(results)
          .hasAtLeastOneElementOfType(ReceiveArrivalResult.Received.class)
          .contains(new ReceiveArrivalResult.ArrivalGone());
      assertThat(total(opened)).isEqualTo(55);
      assertThat(inventory.getArrivalPlan(opened.materialId()).arrivals()).isEmpty();
    }
  }

  @Test
  @DisplayName("在庫の保存と同時なら、20 回とも、成功は片方だけで、もう片方は先の変更を受け取る（BR11.8、NFR4.3）")
  void acceptsOneOfReceiptAndStockSave() throws Exception {
    for (int time = 0; time < TIMES; time++) {
      Opened opened = open("在庫の保存と重なる花材 " + time, "15");

      List<Object> results =
          together(() -> receive(opened), () -> saveStock(opened.materialId(), 1, "7"));

      if (results.getFirst() instanceof ReceiveArrivalResult.Received received) {
        assertThat(results.get(1)).isInstanceOf(StockSaveResult.Conflict.class);
        assertThat(total(opened)).isEqualTo(55);
        assertThat(inventory.getArrivalPlan(opened.materialId())).isEqualTo(received.plan());
      } else {
        assertThat(results.get(0)).isInstanceOf(ReceiveArrivalResult.Conflict.class);
        assertThat(results.get(1)).isInstanceOf(StockSaveResult.Saved.class);
        assertThat(total(opened)).isEqualTo(7);
        assertThat(inventory.getArrivalPlan(opened.materialId())).isEqualTo(opened.plan());
      }
    }
  }

  @Test
  @DisplayName("入荷予定の保存と同時なら、20 回とも、成功は片方だけで、もう片方は先の変更を受け取る（BR11.8、NFR4.3）")
  void acceptsOneOfReceiptAndPlanSave() throws Exception {
    for (int time = 0; time < TIMES; time++) {
      Opened opened = open("予定の保存と重なる花材 " + time, "15");
      ArrivalInput kept = new ArrivalInput(opened.arrivalId(), "2026-12-19", "16");

      List<Object> results =
          together(() -> receive(opened), () -> savePlan(opened.materialId(), 1, kept));

      if (results.getFirst() instanceof ReceiveArrivalResult.Received) {
        // 版の番号が違うので、なくなった行の誤りではなく、先の変更として返る（W12）
        assertThat(results.get(1)).isInstanceOf(ArrivalPlanSaveResult.Conflict.class);
        assertThat(total(opened)).isEqualTo(55);
        assertThat(inventory.getArrivalPlan(opened.materialId()).arrivals()).isEmpty();
      } else {
        assertThat(results.get(0)).isInstanceOf(ReceiveArrivalResult.Conflict.class);
        assertThat(results.get(1)).isInstanceOf(ArrivalPlanSaveResult.Saved.class);
        assertThat(inventory.getStock(opened.materialId())).contains(opened.stock());
      }
    }
  }

  @Test
  @DisplayName("在庫の保存と入荷予定の保存が同時でも、20 回とも、両方が成功する（BR12.1、NFR4.4）")
  void acceptsBothSaves() throws Exception {
    for (int time = 0; time < TIMES; time++) {
      Opened opened = open("別々に保存する花材 " + time, "15");
      ArrivalInput kept = new ArrivalInput(opened.arrivalId(), "2026-12-19", "16");

      List<Object> results =
          together(
              () -> saveStock(opened.materialId(), 1, "7"),
              () -> savePlan(opened.materialId(), 1, kept));

      assertThat(results.get(0)).isInstanceOf(StockSaveResult.Saved.class);
      assertThat(results.get(1)).isInstanceOf(ArrivalPlanSaveResult.Saved.class);
    }
  }

  @Test
  @DisplayName("ほかの人が行を押さえていても、待つ時間の合計は 10 秒より短い。何も変えずに失敗する（NFR3.5、RD9）")
  void waitsLessThanTenSeconds() throws Exception {
    Opened opened = open("押さえられている花材", "15");

    Duration stockWait = waitWhileLocked("stock", opened);
    Duration planWait = waitWhileLocked("arrival_plan", opened);

    Duration connectionWait =
        Duration.ofMillis(dataSource.unwrap(HikariDataSource.class).getConnectionTimeout());
    assertThat(connectionWait.plus(stockWait).plus(planWait)).isLessThan(Duration.ofSeconds(10));
    assertThat(inventory.getStock(opened.materialId())).contains(opened.stock());
    assertThat(inventory.getArrivalPlan(opened.materialId())).isEqualTo(opened.plan());
  }

  /** 表の行をほかの人が押さえている間に「入荷した」を押し、失敗するまでの時間を返す。 */
  private Duration waitWhileLocked(String table, Opened opened) {
    return new TransactionTemplate(transactions)
        .execute(_ -> {
          database
              .sql("SELECT version FROM " + table + " WHERE material_id = :materialId FOR UPDATE")
              .param("materialId", opened.materialId())
              .query(Integer.class)
              .single();
          long start = System.nanoTime();
          Throwable failure =
              CompletableFuture.supplyAsync(() -> receive(opened))
                  .handle((_, thrown) -> thrown)
                  .join();
          Duration waited = Duration.ofNanos(System.nanoTime() - start);
          assertThat(failure).hasCauseInstanceOf(DataAccessException.class);
          return waited;
        });
  }

  /** 在庫 40 本と、決めた本数の予定を入れ、画面を開いたときの内容を返す。 */
  private Opened open(String name, String... quantities) {
    String materialId = registerMaterial(name);
    StockSaveResult stock =
        inventory.replaceStock(materialId, List.of(new LotInput("2026-12-18", "40")), 0, YESTERDAY);
    ArrivalInput[] rows = new ArrivalInput[quantities.length];
    for (int row = 0; row < rows.length; row++) {
      rows[row] = new ArrivalInput("", "2026-12-19", quantities[row]);
    }
    ArrivalPlanSaveResult plan = savePlan(materialId, 0, rows);
    return new Opened(
        ((StockSaveResult.Saved) stock).stock(), ((ArrivalPlanSaveResult.Saved) plan).plan());
  }

  private ReceiveArrivalResult receive(Opened opened) {
    return inventory.receiveArrival(
        new ReceiptInput(
            opened.materialId(),
            opened.arrivalId(),
            "2026-12-19",
            "15",
            "",
            opened.stock().version(),
            opened.plan().version()),
        NOW);
  }

  private StockSaveResult saveStock(String materialId, int version, String quantity) {
    return inventory.replaceStock(
        materialId, List.of(new LotInput("2026-12-18", quantity)), version, NOW);
  }

  private ArrivalPlanSaveResult savePlan(String materialId, int version, ArrivalInput... rows) {
    return inventory.replaceArrivalPlan(materialId, List.of(rows), version, NOW);
  }

  private int total(Opened opened) {
    return inventory.getStock(opened.materialId()).orElseThrow().lots().stream()
        .mapToInt(StockView.Lot::quantity)
        .sum();
  }

  @SafeVarargs
  private static List<Object> together(Callable<Object>... operations) throws Exception {
    CyclicBarrier start = new CyclicBarrier(operations.length);
    List<Callable<Object>> waiting = new ArrayList<>();
    for (Callable<Object> operation : operations) {
      waiting.add(() -> {
        start.await();
        return operation.call();
      });
    }
    List<Object> results = new ArrayList<>();
    try (ExecutorService people = Executors.newFixedThreadPool(operations.length)) {
      for (Future<Object> result : people.invokeAll(waiting)) {
        results.add(result.get());
      }
    }
    return results;
  }

  /** 画面を開いたときの、在庫と入荷予定。 */
  private record Opened(StockView stock, ArrivalPlanView plan) {

    private String materialId() {
      return stock.materialId();
    }

    /** 移す予定。1 行目。 */
    private String arrivalId() {
      return plan.arrivals().getFirst().arrivalId();
    }
  }
}
