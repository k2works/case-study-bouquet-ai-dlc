package bouquet.stockplanning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bouquet.shared.database.ObservedDataSource;
import bouquet.testing.Fixtures;
import bouquet.testing.TestDatabase;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;

@Tag("u1")
@DisplayName("在庫と予定の読み取り（NFR1.3、NFR2.3、NFR10.6、BR5.1）")
class StockStoreTest {
  private static final LocalDate TODAY = LocalDate.of(2026, 4, 1);

  private static TestDatabase database;
  private static StockStore store;

  @BeforeAll
  static void start() {
    database = TestDatabase.migrated();
    store = new StockStore(database.asApp());
  }

  @BeforeEach
  void clear() {
    Fixtures.clearBusinessData(database.asOwner());
    Fixtures.item(database.asOwner(), "BA001", 3);
    Fixtures.item(database.asOwner(), "KA001", 5);
  }

  @Test
  @DisplayName("使用予定は、今日以降だけを、単品と出荷日ごとに合計して読む")
  void readsFutureUsesSummed() {
    store.insertPlannedUse("U0", "O0", TODAY.minusDays(1), new ItemQuantity("BA001", 9));
    store.insertPlannedUse("U1", "O1", TODAY, new ItemQuantity("BA001", 30));
    store.insertPlannedUse("U2", "O2", TODAY, new ItemQuantity("BA001", 20));
    store.insertPlannedUse("U3", "O2", TODAY, new ItemQuantity("KA001", 5));

    assertThat(store.readUsesFrom(TODAY, null))
        .containsExactlyInAnyOrder(
            new DailyUse("BA001", TODAY, 50), new DailyUse("KA001", TODAY, 5));
    assertThat(store.readUsesFrom(TODAY, List.of("KA001")))
        .containsExactly(new DailyUse("KA001", TODAY, 5));
  }

  @Test
  @DisplayName("入荷予定は今日以降だけ、入荷分は残りがあるものだけを読む")
  void readsFutureArrivalsAndRemainingLots() {
    var arrival = new PlannedArrival("P1", "BA001", TODAY, 100);
    store.insertPlannedArrival(arrival);
    store.insertPlannedArrival(new PlannedArrival("P0", "BA001", TODAY.minusDays(1), 100));
    var remaining = lot("L1", 20);
    store.insertLot(remaining);
    store.insertLot(lot("L2", 0));

    assertThat(store.readArrivalsFrom(TODAY, null)).containsExactly(arrival);
    assertThat(store.readRemainingLots(null)).containsExactly(remaining);
  }

  @Test
  @DisplayName("問い合わせは、値を含まない名前と、かかった時間で知らせる")
  void observesQueriesByName() {
    var names = new ArrayList<String>();
    var times = new ArrayList<Duration>();
    var observed =
        JdbcClient.create(
            new ObservedDataSource(
                database.appDataSource(),
                (name, time) -> {
                  names.add(name);
                  times.add(time);
                }));

    observed.sql("/* test.sleep */ SELECT pg_sleep(0.05)").query().listOfRows();
    observed
        .sql("/* test.find */ SELECT name FROM item WHERE item_code = :code")
        .param("code", "HIMITSU")
        .query(String.class)
        .list();
    observed.sql("SELECT 1").query(Integer.class).single();
    assertThatThrownBy(() -> observed.sql("/* test.fail */ SELECT 1 / 0").query().listOfRows())
        .isInstanceOf(DataAccessException.class);

    assertThat(names).containsExactly("test.sleep", "test.find", "名前のない問い合わせ", "test.fail");
    assertThat(times.getFirst()).isGreaterThanOrEqualTo(Duration.ofMillis(50));
  }

  private static StockLot lot(String id, int remaining) {
    return new StockLot(
        id,
        "BA001",
        TODAY.minusDays(1),
        TODAY.plusDays(2),
        100,
        remaining,
        StockLot.Origin.PURCHASE,
        "P-" + id,
        1);
  }
}
