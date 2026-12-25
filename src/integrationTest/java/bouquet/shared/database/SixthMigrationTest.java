package bouquet.shared.database;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import bouquet.testing.Fixtures;
import bouquet.testing.TestDatabase;
import java.sql.SQLException;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.core.NestedExceptionUtils;

@Tag("u6")
@DisplayName("番号 6 の表の変更（NFR14.9、BR38.1、BR38.2、NFR3.31、NFR3.32）")
class SixthMigrationTest {
  private static final String CUSTOMER_ID = "0123456789abcdef0123456789abcdef";
  private static final String HISTORY =
      """
      INSERT INTO order_delivery_change
        (order_number, change_no, previous_delivery_date, new_delivery_date, staff_id, changed_at)
      VALUES (:number, :no, :previous, :next, :staff, now())
      """;

  private static TestDatabase database;

  @BeforeAll
  static void prepare() {
    database = TestDatabase.migrated();
    var owner = database.asOwner();
    Fixtures.item(owner, "BA001", 3);
    Fixtures.product(owner, "PR1", "BA001");
    owner
        .sql(
            "INSERT INTO customer (customer_id, name, email, password_proof, created_at)"
                + " VALUES (:id, '山田', 'a@example.com', 'proof', now())")
        .param("id", CUSTOMER_ID)
        .update();
    insertOrder("O000001");
  }

  private static void insertOrder(String number) {
    database
        .asOwner()
        .sql(
            """
            INSERT INTO shop_order
              (order_number, customer_id, submission_key, product_code, product_name, price,
               delivery_date, ship_date, recipient_name, recipient_address, recipient_phone,
               sender_name, message, status, ordered_at)
            VALUES (:number, :customer, :key, 'PR1', '花束', 3300, '2026-04-10', '2026-04-09',
                    '宛名', '住所', '0312345678', '送り主', '', 'accepted', now())
            """)
        .param("number", number)
        .param("customer", CUSTOMER_ID)
        .param("key", "key-" + number)
        .update();
  }

  private static int history(
      org.springframework.jdbc.core.simple.JdbcClient jdbc,
      String number,
      int no,
      String previous,
      String next,
      String staff) {
    return jdbc.sql(HISTORY)
        .param("number", number)
        .param("no", no)
        .param("previous", java.sql.Date.valueOf(previous))
        .param("next", java.sql.Date.valueOf(next))
        .param("staff", staff)
        .update();
  }

  private static String sqlState(Runnable action) {
    var thrown = catchThrowable(action::run);
    var root = NestedExceptionUtils.getMostSpecificCause(thrown);
    return root instanceof SQLException e ? e.getSQLState() : String.valueOf(root);
  }

  @Test
  @DisplayName("履歴の表があり、受注ごとの通し番号が主キー")
  void hasTableAndKey() {
    var owner = database.asOwner();
    assertThat(
            owner
                .sql("SELECT to_regclass('order_delivery_change') IS NOT NULL")
                .query(Boolean.class)
                .single())
        .isTrue();
    assertThat(
            owner
                .sql(
                    "SELECT string_agg(a.attname, ',' ORDER BY k.ord) FROM pg_index i"
                        + " JOIN LATERAL unnest(i.indkey) WITH ORDINALITY AS k(attnum, ord) ON true"
                        + " JOIN pg_attribute a ON a.attrelid = i.indrelid AND a.attnum = k.attnum"
                        + " WHERE i.indrelid = 'order_delivery_change'::regclass AND i.indisprimary")
                .query(String.class)
                .single())
        .isEqualTo("order_number,change_no");
    assertThat(history(owner, "O000001", 1, "2026-04-10", "2026-04-12", "suzuki")).isEqualTo(1);
    assertThat(sqlState(() -> history(owner, "O000001", 1, "2026-04-12", "2026-04-14", "suzuki")))
        .as("同じ通し番号")
        .isEqualTo("23505");
  }

  @Test
  @DisplayName("通し番号 0、同じ日、不正な担当者の形、ない受注は断る")
  void rejectsInvalidRows() {
    var owner = database.asOwner();
    assertThat(sqlState(() -> history(owner, "O000001", 0, "2026-04-10", "2026-04-12", "suzuki")))
        .isEqualTo("23514");
    assertThat(sqlState(() -> history(owner, "O000001", 7, "2026-04-10", "2026-04-10", "suzuki")))
        .isEqualTo("23514");
    assertThat(sqlState(() -> history(owner, "O000001", 7, "2026-04-10", "2026-04-11", "Suzuki")))
        .isEqualTo("23514");
    assertThat(sqlState(() -> history(owner, "O000001", 7, "2026-04-10", "2026-04-11", "")))
        .isEqualTo("23514");
    assertThat(
            sqlState(
                () -> history(owner, "O000001", 7, "2026-04-10", "2026-04-11", "a".repeat(21))))
        .isEqualTo("23514");
    assertThat(sqlState(() -> history(owner, "O999999", 1, "2026-04-10", "2026-04-11", "suzuki")))
        .isEqualTo("23503");
  }

  @Test
  @DisplayName("担当者の ID に外部キーはなく、担当者がいなくても残せる")
  void staffIsNotAForeignKey() {
    insertOrder("O000002");
    assertThat(history(database.asOwner(), "O000002", 1, "2026-04-10", "2026-04-11", "gone-staff"))
        .isEqualTo(1);
  }

  @Test
  @DisplayName("アプリの利用者は、読むことと足すことだけができ、更新と削除はできない")
  void appCanOnlyReadAndInsert() {
    insertOrder("O000003");
    var app = database.asApp();

    assertThat(history(app, "O000003", 1, "2026-04-10", "2026-04-11", "suzuki")).isEqualTo(1);
    assertThat(app.sql("SELECT count(*) FROM order_delivery_change").query(Integer.class).single())
        .isPositive();
    assertThat(sqlState(() -> app.sql("UPDATE order_delivery_change SET change_no = 9").update()))
        .isEqualTo("42501");
    assertThat(sqlState(() -> app.sql("DELETE FROM order_delivery_change").update()))
        .isEqualTo("42501");
  }

  @Test
  @DisplayName("V5 までの表とデータに当てても既存の行が変わらず、2 回続けても変わらない")
  void addsToFifthVersion() {
    var target = TestDatabase.empty();
    Flyway.configure().dataSource(target.ownerDataSource()).target("5").load().migrate();
    var owner = target.asOwner();
    Fixtures.item(owner, "BA001", 3);
    Fixtures.product(owner, "PR1", "BA001");
    owner
        .sql(
            "INSERT INTO customer (customer_id, name, email, password_proof, created_at)"
                + " VALUES (:id, '山田', 'a@example.com', 'proof', now())")
        .param("id", CUSTOMER_ID)
        .update();
    owner
        .sql(
            """
            INSERT INTO shop_order
              (order_number, customer_id, submission_key, product_code, product_name, price,
               delivery_date, ship_date, recipient_name, recipient_address, recipient_phone,
               sender_name, message, status, ordered_at)
            VALUES ('O000001', :customer, 'k', 'PR1', '花束', 3300, '2026-04-10', '2026-04-09',
                    '宛名', '住所', '0312345678', '送り主', '', 'accepted', now())
            """)
        .param("customer", CUSTOMER_ID)
        .update();
    var migration = new DatabaseMigration(target.ownerDataSource());

    assertThat(migration.migrate()).isEqualTo(1);
    assertThat(migration.migrate()).isZero();

    assertThat(
            owner
                .sql("SELECT delivery_date::text || status FROM shop_order")
                .query(String.class)
                .single())
        .isEqualTo("2026-04-10accepted");
    assertThat(
            owner.sql("SELECT count(*) FROM order_delivery_change").query(Integer.class).single())
        .isZero();
  }
}
