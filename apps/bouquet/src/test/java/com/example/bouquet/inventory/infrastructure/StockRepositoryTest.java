package com.example.bouquet.inventory.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.bouquet.bootstrap.DatabaseFile;
import com.example.bouquet.bootstrap.DatabaseSchema;
import com.example.bouquet.inventory.domain.Lot;
import com.example.bouquet.inventory.domain.Stock;
import com.example.bouquet.inventory.domain.StockRepository;
import com.zaxxer.hikari.HikariDataSource;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Tag("u1")
@DisplayName("現在の在庫の保存")
class StockRepositoryTest {

  private static final String ROSE = "m-rose";
  private static final OffsetDateTime NOON = OffsetDateTime.parse("2026-12-19T12:00:00+09:00");
  private static final LocalDate TODAY = LocalDate.parse("2026-12-19");

  @TempDir Path varDir;

  private HikariDataSource dataSource;
  private StockRepository stocks;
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
  @DisplayName("初めての在庫を足すと、ファイルを開き直しても同じ内容で読める")
  void keepsFirstStockAfterReopen() {
    Stock first = stock(1, new Lot(TODAY, 20), new Lot(TODAY.minusDays(1), 40));

    assertThat(stocks.replace(first)).isTrue();

    dataSource.close();
    reopen();
    assertThat(stocks.find(ROSE)).contains(first);
    assertThat(stocks.find("ほかの花材")).isEmpty();
  }

  @Test
  @DisplayName("次の版で入れ替えると、前の行は残らない。ほかの花材の在庫は変わらない")
  void replacesLots() {
    Stock other =
        new Stock("m-tulip", List.of(new Lot(TODAY, 7)), NOON.minusDays(1), NOON.minusDays(1), 1);
    stocks.replace(other);
    stocks.replace(stock(1, new Lot(TODAY, 20), new Lot(TODAY.minusDays(1), 40)));
    Stock second = stock(2, new Lot(TODAY.minusDays(1), 30));

    assertThat(stocks.replace(second)).isTrue();

    assertThat(stocks.find(ROSE)).contains(second);
    assertThat(stocks.find("m-tulip")).contains(other);
  }

  @Test
  @DisplayName("行が 1 つもない在庫は、0 本の記録として読める")
  void keepsEmptyStock() {
    Stock empty = stock(1);

    stocks.replace(empty);

    assertThat(stocks.find(ROSE)).contains(empty);
  }

  @Test
  @DisplayName("すべての在庫を、行ごとまとめて読む。0 本の記録も入り、未入力の花材は入らない（CT7、PD1）")
  void findsEveryStock() {
    assertThat(stocks.findAll()).isEmpty();
    Stock rose = stock(1, new Lot(TODAY, 20), new Lot(TODAY.minusDays(1), 40));
    Stock empty = new Stock("m-lily", List.of(), NOON, NOON, 1);
    Stock tulip = new Stock("m-tulip", List.of(new Lot(TODAY, 7)), NOON, NOON, 1);
    List.of(tulip, rose, empty).forEach(stocks::replace);

    assertThat(stocks.findAll()).containsExactlyInAnyOrder(rose, empty, tulip);
  }

  @Test
  @DisplayName("版の番号が違えば、書き換えない")
  void refusesWrongVersion() {
    Stock first = stock(1, new Lot(TODAY, 20));
    assertThat(stocks.replace(stock(2, new Lot(TODAY, 1)))).isFalse();
    assertThat(stocks.find(ROSE)).isEmpty();
    stocks.replace(first);

    assertThat(stocks.replace(stock(1, new Lot(TODAY, 2)))).isFalse();
    assertThat(stocks.replace(stock(3, new Lot(TODAY, 3)))).isFalse();

    assertThat(stocks.find(ROSE)).contains(first);
  }

  @Test
  @DisplayName("行の途中で失敗したら、前の在庫がそのまま残る")
  void keepsPreviousStockWhenLotFails() {
    Stock first = stock(1, new Lot(TODAY, 20));
    stocks.replace(first);
    Stock broken = stock(2, new Lot(TODAY.minusDays(1), 5), new Lot(TODAY, 6), new Lot(TODAY, 7));

    assertThatThrownBy(() -> unit.executeWithoutResult(_ -> stocks.replace(broken)))
        .isInstanceOf(DataIntegrityViolationException.class);

    assertThat(stocks.find(ROSE)).contains(first);
  }

  @RepeatedTest(5)
  @DisplayName("2 人が同時に保存すると、初めての記録でも入れ替えでも、成功は 1 件だけ")
  void acceptsOnlyOneOfTwoSimultaneousSaves() throws Exception {
    for (int version = 1; version <= 2; version++) {
      Stock mine = stock(version, new Lot(TODAY, 10), new Lot(TODAY.minusDays(2), 1));
      Stock yours = stock(version, new Lot(TODAY, 20));

      List<Boolean> saved = saveTogether(mine, yours);

      assertThat(saved).containsExactlyInAnyOrder(true, false);
      assertThat(stocks.find(ROSE)).contains(saved.get(0) ? mine : yours);
    }
  }

  private List<Boolean> saveTogether(Stock... candidates) throws Exception {
    CyclicBarrier start = new CyclicBarrier(candidates.length);
    List<Callable<Boolean>> saves = new ArrayList<>();
    for (Stock candidate : candidates) {
      saves.add(() ->
          unit.execute(_ -> {
            await(start);
            return stocks.replace(candidate);
          }));
    }
    List<Boolean> results = new ArrayList<>();
    try (ExecutorService people = Executors.newFixedThreadPool(candidates.length)) {
      for (Future<Boolean> save : people.invokeAll(saves)) {
        results.add(save.get());
      }
    }
    return results;
  }

  private static void await(CyclicBarrier start) {
    try {
      start.await();
    } catch (Exception e) {
      throw new AssertionError("そろって始められませんでした", e);
    }
  }

  private static Stock stock(int version, Lot... lots) {
    OffsetDateTime at = NOON.plusMinutes(version);
    return new Stock(ROSE, List.of(lots), at, at, version);
  }

  private void reopen() {
    dataSource = DatabaseFile.dataSource(varDir);
    stocks = new JdbcStockRepository(JdbcClient.create(dataSource));
    unit = new TransactionTemplate(new JdbcTransactionManager(dataSource));
  }
}
