package bouquet.shared.database;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import bouquet.testing.Fixtures;
import bouquet.testing.TestDatabase;
import java.sql.SQLException;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.jdbc.core.simple.JdbcClient;

@Tag("u4")
@DisplayName("番号 4 の表の変更（NFR3.18、NFR2.11、NFR7.11、NFR7.13、NFR14.7）")
class FourthMigrationTest {
  private static final String ORDER =
      """
      INSERT INTO purchase_order
        (purchase_number, item_code, supplier_id, supplier_name, supplier_contact, purchase_unit,
         required_quantity, ordered_quantity, ordered_date, expected_arrival_date, status,
         received_date, received_quantity, lot_id, submission_key, receive_submission_key,
         created_by, updated_by, updated_at)
      VALUES
        (:number, 'BA001', 'S1', '花の市場', '03-1111-1111', 100,
         :required, :ordered, '2026-04-01', '2026-04-05', :status,
         :receivedDate, :receivedQuantity, :lotId, :key, :receiveKey,
         'sato', 'sato', now())
      """;

  private static TestDatabase database;

  @BeforeAll
  static void prepare() {
    database = TestDatabase.migrated();
    Fixtures.item(database.asOwner(), "BA001", 3);
    database
        .asOwner()
        .sql(
            """
            INSERT INTO stock_lot (lot_id, item_code, arrival_date, expiry_date, received_quantity,
                remaining_quantity, origin, purchase_number)
              VALUES ('L1', 'BA001', '2026-04-05', '2026-04-08', 100, 100, 'purchase', 'P000001')
            """)
        .update();
  }

  private static int insert(JdbcClient jdbc, String number, String status, boolean complete) {
    return insertWith(jdbc, number, status, complete, 100, 200, null, null);
  }

  private static int insertWith(
      JdbcClient jdbc,
      String number,
      String status,
      boolean isReceived,
      int required,
      int ordered,
      String key,
      String receiveKey) {
    return jdbc.sql(ORDER)
        .param("number", number)
        .param("required", required)
        .param("ordered", ordered)
        .param("status", status)
        .param("receivedDate", isReceived ? java.sql.Date.valueOf("2026-04-05") : null)
        .param("receivedQuantity", isReceived ? 100 : null)
        .param("lotId", isReceived ? "L1" : null)
        .param("key", key)
        .param("receiveKey", receiveKey)
        .update();
  }

  private static int keyed(JdbcClient jdbc, String column, String number, String key) {
    var isReceive = column.equals("receive_submission_key");
    return insertWith(
        jdbc, number, "pending", false, 100, 100, isReceive ? null : key, isReceive ? key : null);
  }

  @Test
  @DisplayName("Unit 1 から 3 の表とデータに当てても、中身が残り、2 回続けても変わらない。数え場所の最初の値は、残っている番号の最大")
  void addsToThirdVersion() {
    var target = TestDatabase.empty();
    Flyway.configure().dataSource(target.ownerDataSource()).target("3").load().migrate();
    var owner = target.asOwner();
    Fixtures.item(owner, "BA001", 3);
    owner
        .sql(
            """
            INSERT INTO planned_arrival VALUES ('P000009', 'BA001', '2026-04-10', 50),
                                               ('P000004', 'BA001', '2026-04-11', 50);
            INSERT INTO stock_lot (lot_id, item_code, arrival_date, expiry_date, received_quantity,
                remaining_quantity, origin, purchase_number)
              VALUES ('L1', 'BA001', '2026-04-01', '2026-04-04', 100, 100, 'purchase', 'P-1'),
                     ('L2', 'BA001', '2026-04-01', '2026-04-04', 100, 100, 'purchase', 'P000007'),
                     ('L3', 'BA001', '2026-04-01', '2026-04-04', 100, 100, 'initial', NULL)
            """)
        .update();
    var migration = new DatabaseMigration(target.ownerDataSource());

    // 番号 4 と 5 の 2 つ（Unit 5 で番号 5 が足されたため、1 から 2 に直した）。
    // 番号 4、5、6 の 3 つ（Unit 6 で番号 6 が足されたため、2 から 3 に直した）。
    assertThat(migration.migrate()).isEqualTo(4);
    assertThat(migration.migrate()).isZero();

    assertThat(
            owner
                .sql("SELECT last_number FROM purchase_number_counter")
                .query(Integer.class)
                .single())
        .isEqualTo(9);
    assertThat(owner.sql("SELECT count(*) FROM planned_arrival").query(Integer.class).single())
        .isEqualTo(2);
    assertThat(owner.sql("SELECT count(*) FROM stock_lot").query(Integer.class).single())
        .isEqualTo(3);
  }

  @Test
  @DisplayName("残っている入荷予定も入荷分もなければ、数え場所は 0 から始まる。入荷分だけが大きい番号を持つなら、それを使う")
  void startsCounterFromZeroOrLotNumber() {
    var empty = TestDatabase.empty();
    Flyway.configure().dataSource(empty.ownerDataSource()).target("3").load().migrate();
    new DatabaseMigration(empty.ownerDataSource()).migrate();
    assertThat(
            empty
                .asOwner()
                .sql("SELECT last_number FROM purchase_number_counter")
                .query(Integer.class)
                .single())
        .isZero();

    var lots = TestDatabase.empty();
    Flyway.configure().dataSource(lots.ownerDataSource()).target("3").load().migrate();
    Fixtures.item(lots.asOwner(), "BA001", 3);
    lots.asOwner()
        .sql(
            """
            INSERT INTO stock_lot (lot_id, item_code, arrival_date, expiry_date, received_quantity,
                remaining_quantity, origin, purchase_number)
              VALUES ('L1', 'BA001', '2026-04-01', '2026-04-04', 100, 100, 'purchase', 'P000012')
            """)
        .update();
    new DatabaseMigration(lots.ownerDataSource()).migrate();
    assertThat(
            lots.asOwner()
                .sql("SELECT last_number FROM purchase_number_counter")
                .query(Integer.class)
                .single())
        .isEqualTo(12);
  }

  @Test
  @DisplayName("発注の表と数え場所の表ができ、数え場所は 1 行だけを持つ")
  void createsTables() {
    var owner = database.asOwner();

    assertThat(
            owner
                .sql(
                    "SELECT to_regclass('purchase_order') IS NOT NULL AND to_regclass('purchase_number_counter') IS NOT NULL")
                .query(Boolean.class)
                .single())
        .isTrue();
    assertThat(
            owner.sql("SELECT count(*) FROM purchase_number_counter").query(Integer.class).single())
        .isEqualTo(1);
    assertThat(
            sqlState(() -> owner.sql("INSERT INTO purchase_number_counter VALUES (2, 0)").update()))
        .isEqualTo("23514");
  }

  @Test
  @DisplayName("状態が 3 つ以外の行と、番号の形が違う行は断られる。入荷待ちの行は置ける")
  void checksStatusAndNumberForm() {
    var owner = database.asOwner();

    assertThat(insert(owner, "P100001", "pending", false)).isEqualTo(1);
    assertThat(sqlState(() -> insert(owner, "P100002", "shipped", false))).isEqualTo("23514");
    for (var number : List.of("P-1", "P1234567", "p100003", "P10003", "Q100003")) {
      assertThat(sqlState(() -> insert(owner, number, "pending", false))).isEqualTo("23514");
    }
  }

  @Test
  @DisplayName("received のときは入荷した日、本数、入荷分の番号の 3 つがすべて入り、それ以外では 3 つとも空。1 つか 2 つだけの行は断られる")
  void keepsReceivedColumnsTogether() {
    var owner = database.asOwner();

    assertThat(insert(owner, "P200001", "received", true)).isEqualTo(1);
    assertThat(sqlState(() -> insert(owner, "P200002", "received", false))).isEqualTo("23514");
    assertThat(sqlState(() -> insert(owner, "P200003", "pending", true))).isEqualTo("23514");
    assertThat(sqlState(() -> insert(owner, "P200004", "cancelled", true))).isEqualTo("23514");
    var number = "P290001";
    insert(owner, number, "pending", false);
    for (var partial :
        List.of(
            "received_date = '2026-04-05'",
            "received_quantity = 5",
            "lot_id = 'L1'",
            "received_date = '2026-04-05', received_quantity = 5",
            "received_quantity = 5, lot_id = 'L1'",
            "received_date = '2026-04-05', lot_id = 'L1'")) {
      assertThat(
              sqlState(() ->
                  owner
                      .sql("UPDATE purchase_order SET " + partial + " WHERE purchase_number = :n")
                      .param("n", number)
                      .update()))
          .as(partial)
          .isEqualTo("23514");
    }
    assertThat(
            owner
                .sql(
                    "UPDATE purchase_order SET status = 'received', received_date = '2026-04-05',"
                        + " received_quantity = 5, lot_id = 'L1' WHERE purchase_number = :n")
                .param("n", number)
                .update())
        .isEqualTo(1);
  }

  @Test
  @DisplayName("本数は 1 以上、発注する本数は購入単位数の倍数で必要な本数以上、入荷した日は発注の日以降")
  void checksQuantitiesAndDates() {
    var owner = database.asOwner();

    assertThat(sqlState(() -> insertWith(owner, "P300001", "pending", false, 0, 100, null, null)))
        .isEqualTo("23514");
    assertThat(sqlState(() -> insertWith(owner, "P300002", "pending", false, 50, 0, null, null)))
        .isEqualTo("23514");
    assertThat(sqlState(() -> insertWith(owner, "P300003", "pending", false, 50, 150, null, null)))
        .isEqualTo("23514");
    assertThat(sqlState(() -> insertWith(owner, "P300004", "pending", false, 150, 100, null, null)))
        .isEqualTo("23514");
    assertThat(insertWith(owner, "P300005", "pending", false, 120, 200, null, null)).isEqualTo(1);
    assertThat(
            sqlState(() ->
                owner
                    .sql(
                        "UPDATE purchase_order SET status = 'received', received_date = '2026-03-31',"
                            + " received_quantity = 5, lot_id = 'L1' WHERE purchase_number = 'P300005'")
                    .update()))
        .isEqualTo("23514");
    // 数の上限は、表に入れない。上限（100000）を超える本数も、表は断らない。
    assertThat(insertWith(owner, "P300006", "pending", false, 100_100, 100_100, null, null))
        .isEqualTo(1);
  }

  @ParameterizedTest
  @ValueSource(strings = {"submission_key", "receive_submission_key"})
  @DisplayName("送信ごとの番号は、空でもよく何件でも置ける。空でない番号は一意で、空文字と 101 文字は置けない")
  void keepsSubmissionKeysUnique(String column) {
    var owner = database.asOwner();
    var base = column.equals("receive_submission_key") ? 410_000 : 400_000;

    assertThat(keyed(owner, column, "P" + (base + 1), "a")).isEqualTo(1);
    assertThat(sqlState(() -> keyed(owner, column, "P" + (base + 2), "a"))).isEqualTo("23505");
    assertThat(sqlState(() -> keyed(owner, column, "P" + (base + 3), ""))).isEqualTo("23514");
    assertThat(sqlState(() -> keyed(owner, column, "P" + (base + 4), "x".repeat(101))))
        .isEqualTo("23514");
    assertThat(keyed(owner, column, "P" + (base + 5), "x".repeat(100))).isEqualTo(1);
    keyed(owner, column, "P" + (base + 6), null);
    keyed(owner, column, "P" + (base + 7), null);
    assertThat(
            owner
                .sql("SELECT count(*) FROM purchase_order WHERE " + column + " IS NULL")
                .query(Integer.class)
                .single())
        .isGreaterThanOrEqualTo(2);
  }

  @Test
  @DisplayName("索引が足されている。送信ごとの番号の索引は、空でないものだけを対象にした一意の索引")
  void createsIndexes() {
    var definitions =
        database
            .asOwner()
            .sql(
                "SELECT indexname || ' ' || indexdef FROM pg_indexes"
                    + " WHERE schemaname = 'public' AND tablename = 'purchase_order'")
            .query(String.class)
            .list();

    assertThat(definitions)
        .anyMatch(one -> one.contains("(status, purchase_number DESC)"))
        .anyMatch(one -> one.contains("(status, expected_arrival_date, purchase_number)"))
        .anyMatch(one -> one.contains("(item_code, status)"))
        .anyMatch(one ->
            one.contains("UNIQUE")
                && one.contains("(submission_key)")
                && one.contains("submission_key IS NOT NULL"))
        .anyMatch(one ->
            one.contains("UNIQUE")
                && one.contains("(receive_submission_key)")
                && one.contains("receive_submission_key IS NOT NULL"));
  }

  @Test
  @DisplayName("ふだんの使い手は、発注を読み、足し、変えられるが、消せない。数え場所は読み、変えられるが、足せず消せない")
  void restrictsApplicationUser() {
    var app = database.asApp();
    var owner = database.asOwner();
    insert(owner, "P500001", "pending", false);

    assertThat(app.sql("SELECT count(*) FROM purchase_order").query(Integer.class).single())
        .isPositive();
    assertThat(insertWith(app, "P500002", "pending", false, 100, 100, null, null)).isEqualTo(1);
    assertThat(
            app.sql(
                    "UPDATE purchase_order SET version = version + 1 WHERE purchase_number = 'P500002'")
                .update())
        .isEqualTo(1);
    assertThat(sqlState(() -> app.sql("DELETE FROM purchase_order").update())).isEqualTo("42501");
    assertThat(
            app.sql("SELECT last_number FROM purchase_number_counter")
                .query(Integer.class)
                .single())
        .isNotNull();
    assertThat(app.sql("UPDATE purchase_number_counter SET last_number = last_number").update())
        .isEqualTo(1);
    assertThat(sqlState(() -> app.sql("DELETE FROM purchase_number_counter").update()))
        .isEqualTo("42501");
    assertThat(
            sqlState(() -> app.sql("INSERT INTO purchase_number_counter VALUES (1, 0)").update()))
        .isEqualTo("42501");
  }

  @Test
  @DisplayName("単品と仕入先と入荷分を指さない行は置けない。仕入先の控えは、基本情報が変わっても変わらない")
  void referencesAndKeepsCopies() {
    var owner = database.asOwner();

    assertThat(
            sqlState(() ->
                owner
                    .sql(
                        "INSERT INTO purchase_order (purchase_number, item_code, supplier_id,"
                            + " supplier_name, supplier_contact, purchase_unit, required_quantity,"
                            + " ordered_quantity, ordered_date, expected_arrival_date, status,"
                            + " created_by, updated_by, updated_at) VALUES ('P600001', 'NONE', 'S1',"
                            + " 'a', 'b', 100, 1, 100, '2026-04-01', '2026-04-05', 'pending', 's', 's', now())")
                    .update()))
        .isEqualTo("23503");
    insert(owner, "P600002", "pending", false);
    owner.sql("UPDATE supplier SET name = '別の名前' WHERE supplier_id = 'S1'").update();
    assertThat(
            owner
                .sql("SELECT supplier_name FROM purchase_order WHERE purchase_number = 'P600002'")
                .query(String.class)
                .single())
        .isEqualTo("花の市場");
  }

  private static String sqlState(Runnable work) {
    var cause = NestedExceptionUtils.getRootCause(catchThrowable(work::run));
    return cause instanceof SQLException e ? e.getSQLState() : String.valueOf(cause);
  }
}
