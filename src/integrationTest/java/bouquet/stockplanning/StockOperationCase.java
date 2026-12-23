package bouquet.stockplanning;

import bouquet.shared.Actor;
import bouquet.shared.FieldError;
import bouquet.shared.Result;
import bouquet.stockplanning.StockLot.Origin;
import bouquet.testing.Fixtures;
import bouquet.testing.LoggedOperation;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;

/** 使い始めの登録、廃棄、修正のテストの土台。日本時間の 2026年4月1日 9:15 から始める。 */
abstract class StockOperationCase {
  static final String NOW = "2026-04-01T00:15:00Z";
  static final Actor SATO = Actor.staff("sato", true);
  static final Actor TANAKA = Actor.staff("tanaka", false);
  static final LocalDate TODAY = LocalDate.of(2026, 4, 1);
  private static final AtomicInteger NUMBER = new AtomicInteger();

  static TestDatabase database;
  static TestClock clock;
  static TestApp app;
  static StockPlanning planning;

  @BeforeAll
  static void startApp() {
    database = TestDatabase.migrated();
    clock = new TestClock(NOW);
    app = TestApp.withoutWeb(database.app(), clock);
    planning = app.get(StockPlanning.class);
  }

  @AfterAll
  static void stopApp() {
    app.close();
  }

  @BeforeEach
  void prepareItems() {
    clock.set(NOW);
    Fixtures.clearBusinessData(database.asOwner());
    Fixtures.item(database.asOwner(), "BA001", 3);
    Fixtures.item(database.asOwner(), "KA001", 5);
  }

  /** 発注した入荷分を 1 つ作る。増減の記録は、入荷のものが 1 件残る。 */
  static StockLot purchased(String itemCode, LocalDate arrival, int quantity) {
    return planning
        .receiveLot(
            SATO,
            new NewLot(
                itemCode, arrival, quantity, Origin.PURCHASE, "P-" + NUMBER.incrementAndGet()))
        .value();
  }

  static StockLot current(String lotId) {
    return planning.findLot(lotId).orElseThrow();
  }

  /** 「種類 増減 前 後 業務の日付 担当者 印」の形で、足した順に返す。 */
  static List<String> changesOf(String lotId) {
    return database
        .asOwner()
        .sql(
            """
            SELECT concat_ws(' ', kind, quantity, quantity_before, quantity_after, business_date,
                             coalesce(staff_id, 'null'), coalesce(submission_key, 'null'))
            FROM stock_change WHERE lot_id = :id ORDER BY recorded_at, stock_change_id
            """)
        .param("id", lotId)
        .query(String.class)
        .list();
  }

  static int countChanges() {
    return database
        .asOwner()
        .sql("SELECT count(*) FROM stock_change")
        .query(Integer.class)
        .single();
  }

  static List<LoggedOperation> operations() {
    return LoggedOperation.readAll(database.asOwner());
  }

  static String reasonOf(Result<?> result) {
    return result.refusal().reason();
  }

  static List<String> fieldsOf(Result<?> result) {
    return result.refusal().fieldErrors().stream().map(FieldError::field).toList();
  }

  static List<String> messagesOf(Result<?> result) {
    return result.refusal().fieldErrors().stream().map(FieldError::message).toList();
  }
}
