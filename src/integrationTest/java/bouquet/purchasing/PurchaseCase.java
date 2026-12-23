package bouquet.purchasing;

import bouquet.shared.Actor;
import bouquet.shared.FieldError;
import bouquet.shared.Result;
import bouquet.stockplanning.StockPlanning;
import bouquet.testing.Fixtures;
import bouquet.testing.LoggedOperation;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;

/**
 * 発注と入荷のテストの土台。日本時間の 2026年4月1日 9:15 から始める。
 *
 * <p>単品 BA001（品質維持可能日数 3、リードタイム 2、購入単位 100）と、仕入先 S1 を用意する。
 */
abstract class PurchaseCase {
  static final String NOW = "2026-04-01T00:15:00Z";
  static final Actor SATO = Actor.staff("sato", true);
  static final Actor TANAKA = Actor.staff("tanaka", false);
  static final LocalDate TODAY = LocalDate.of(2026, 4, 1);

  static TestDatabase database;
  static TestClock clock;
  static TestApp app;
  static StockPlanning planning;
  static Purchasing purchasing;

  @BeforeAll
  static void startApp() {
    database = TestDatabase.migrated();
    clock = new TestClock(NOW);
    app = TestApp.withoutWeb(database.app(), clock);
    planning = app.get(StockPlanning.class);
    purchasing = app.get(Purchasing.class);
  }

  @AfterAll
  static void stopApp() {
    app.close();
  }

  @BeforeEach
  void prepareItems() {
    clock.set(NOW);
    clearFailures();
    Fixtures.clearBusinessData(database.asOwner());
    Fixtures.item(database.asOwner(), "BA001", 3);
    Fixtures.item(database.asOwner(), "KA001", 5);
  }

  @AfterEach
  void removeFailures() {
    clearFailures();
  }

  static NewPurchase purchase(String itemCode, Integer required, LocalDate expected, int key) {
    return new NewPurchase(itemCode, required, null, expected, key(key));
  }

  /** 発注を 1 件記録する。 */
  static PurchaseOrder recorded(String itemCode, int required, LocalDate expected, int key) {
    return purchasing.record(SATO, purchase(itemCode, required, expected, key)).value();
  }

  /** 表への書き込みの時に、例外を出させる（途中の段の失敗を作る。製品の部品には差し込みの口を置かない）。 */
  static void failOn(String table, String event) {
    clearFailures();
    database
        .asOwner()
        .sql(
            """
            CREATE FUNCTION purchase_test_fail() RETURNS trigger LANGUAGE plpgsql AS $$
            BEGIN RAISE EXCEPTION 'injected failure'; END $$
            """)
        .update();
    database
        .asOwner()
        .sql(
            "CREATE TRIGGER purchase_test_fail BEFORE "
                + event
                + " ON "
                + table
                + " FOR EACH ROW EXECUTE FUNCTION purchase_test_fail()")
        .update();
    failingTable = table;
  }

  private static String failingTable;

  static void clearFailures() {
    if (failingTable != null) {
      database
          .asOwner()
          .sql("DROP TRIGGER IF EXISTS purchase_test_fail ON " + failingTable)
          .update();
      failingTable = null;
    }
    database.asOwner().sql("DROP FUNCTION IF EXISTS purchase_test_fail()").update();
  }

  /** 送信ごとの番号。番号ごとに、32 桁の 16 進数になる。 */
  static String key(int number) {
    return "%032x".formatted(number);
  }

  static List<String> orderStates() {
    return database
        .asOwner()
        .sql("SELECT purchase_number || ' ' || status FROM purchase_order ORDER BY purchase_number")
        .query(String.class)
        .list();
  }

  static int count(String table) {
    return database.asOwner().sql("SELECT count(*) FROM " + table).query(Integer.class).single();
  }

  static List<String> arrivalNumbers() {
    return database
        .asOwner()
        .sql("SELECT purchase_number FROM planned_arrival ORDER BY purchase_number")
        .query(String.class)
        .list();
  }

  static int counter() {
    return database
        .asOwner()
        .sql("SELECT last_number FROM purchase_number_counter")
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

  /** 業務の部品を通さず、発注の行を直接入れる。 */
  static void insertOrder(String number, String itemCode, String status, LocalDate expected) {
    database
        .asOwner()
        .sql(
            """
            INSERT INTO purchase_order
              (purchase_number, item_code, supplier_id, supplier_name, supplier_contact,
               purchase_unit, required_quantity, ordered_quantity, ordered_date,
               expected_arrival_date, status, created_by, updated_by, updated_at)
            VALUES (:number, :item, 'S1', '花の市場', '03-1111-1111', 100, 100, 100,
                    '2026-03-01', :expected, :status, 'sato', 'sato', now())
            """)
        .param("number", number)
        .param("item", itemCode)
        .param("expected", expected)
        .param("status", status)
        .update();
  }
}
