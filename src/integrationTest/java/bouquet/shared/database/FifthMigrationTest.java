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
import org.springframework.core.NestedExceptionUtils;
import org.springframework.jdbc.core.simple.JdbcClient;

@Tag("u5")
@DisplayName("番号 5 の表の変更（NFR14.8、NFR9.11、NFR7.20）")
class FifthMigrationTest {
  private static final String CUSTOMER_ID = "0123456789abcdef0123456789abcdef";
  private static final String ORDER =
      """
      INSERT INTO shop_order
        (order_number, customer_id, submission_key, product_code, product_name, price,
         delivery_date, ship_date, recipient_name, recipient_address, recipient_phone, sender_name,
         message, status, ordered_at, shipped_on, could_not_ship_on, anonymized_at)
      VALUES
        (:number, :customer, :key, 'PR1', '花束', 3300,
         :delivery, :ship, :name, :address, :phone, :sender,
         :message, :status, now(), :shippedOn, :couldNotShipOn, :anonymizedAt)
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
            """
            INSERT INTO customer (customer_id, name, email, password_proof, created_at)
            VALUES (:id, '山田', 'a@example.com', 'proof', now())
            """)
        .param("id", CUSTOMER_ID)
        .update();
  }

  private static int order(
      JdbcClient jdbc,
      String number,
      String key,
      String delivery,
      String ship,
      String phone,
      String status,
      String shippedOn,
      String couldNotShipOn) {
    return jdbc.sql(ORDER)
        .param("number", number)
        .param("customer", CUSTOMER_ID)
        .param("key", key)
        .param("delivery", java.sql.Date.valueOf(delivery))
        .param("ship", java.sql.Date.valueOf(ship))
        .param("name", "宛名")
        .param("address", "住所")
        .param("phone", phone)
        .param("sender", "送り主")
        .param("message", "")
        .param("status", status)
        .param("shippedOn", shippedOn == null ? null : java.sql.Date.valueOf(shippedOn))
        .param(
            "couldNotShipOn", couldNotShipOn == null ? null : java.sql.Date.valueOf(couldNotShipOn))
        .param("anonymizedAt", null)
        .update();
  }

  private static String sqlState(Runnable action) {
    var thrown = catchThrowable(action::run);
    var root = NestedExceptionUtils.getMostSpecificCause(thrown);
    return root instanceof SQLException e ? e.getSQLState() : String.valueOf(root);
  }

  @Test
  @DisplayName("V4 までの表とデータに当てても中身が残り、2 回続けても変わらない。連番は使用予定の最大から始まる")
  void addsToFourthVersion() {
    var target = TestDatabase.empty();
    Flyway.configure().dataSource(target.ownerDataSource()).target("4").load().migrate();
    var owner = target.asOwner();
    Fixtures.item(owner, "BA001", 3);
    owner
        .sql(
            """
            INSERT INTO planned_use (planned_use_id, order_number, item_code, ship_date, quantity)
            VALUES
              ('U1', 'O000007', 'BA001', '2026-04-10', 1),
              ('U2', 'CHECK-1', 'BA001', '2026-04-10', 1),
              ('U3', 'O12', 'BA001', '2026-04-10', 1),
              ('U4', 'O000003', 'BA001', '2026-04-10', 1)
            """)
        .update();
    var migration = new DatabaseMigration(target.ownerDataSource());

    // 番号 5 と 6 の 2 つ（Unit 6 で番号 6 が足されたため、1 から 2 に直した）。
    assertThat(migration.migrate()).isEqualTo(3);
    assertThat(migration.migrate()).isZero();

    assertThat(owner.sql("SELECT count(*) FROM planned_use").query(Integer.class).single())
        .isEqualTo(4);
    assertThat(owner.sql("SELECT nextval('order_number_seq')").query(Long.class).single())
        .isEqualTo(8L);
  }

  @Test
  @DisplayName("使用予定に O と 6 桁の番号がなければ、連番は 1 から始まる")
  void startsFromOneWithoutOrders() {
    var empty = TestDatabase.migrated();

    assertThat(empty.asOwner().sql("SELECT nextval('order_number_seq')").query(Long.class).single())
        .isEqualTo(1L);
  }

  @Test
  @DisplayName("連番は上限 999999 を超えると断られ、一周しない")
  void sequenceStopsAtLimit() {
    var target = TestDatabase.migrated();
    var owner = target.asOwner();
    owner.sql("SELECT setval('order_number_seq', 999999, true)").query(Long.class).single();

    assertThat(
            sqlState(
                () -> owner.sql("SELECT nextval('order_number_seq')").query(Long.class).single()))
        .isEqualTo("2200H");
  }

  @Test
  @DisplayName("受注の形の約束を守る。出荷日は届け日の前日、状態と日付の組が合う")
  void checksOrderShape() {
    var owner = database.asOwner();

    assertThat(
            order(
                owner,
                "O000001",
                "K1",
                "2026-04-10",
                "2026-04-09",
                "09011112222",
                "accepted",
                null,
                null))
        .isEqualTo(1);
    assertThat(
            sqlState(() ->
                order(
                    owner,
                    "O000002",
                    "K2",
                    "2026-04-10",
                    "2026-04-08",
                    "09011112222",
                    "accepted",
                    null,
                    null)))
        .isEqualTo("23514");
    assertThat(
            sqlState(() ->
                order(
                    owner,
                    "O000003",
                    "K3",
                    "2026-04-10",
                    "2026-04-09",
                    "123",
                    "accepted",
                    null,
                    null)))
        .isEqualTo("23514");
    for (var number : List.of("O1", "o000004", "O0000044", "X000004")) {
      assertThat(
              sqlState(() ->
                  order(
                      owner,
                      number,
                      "K-" + number,
                      "2026-04-10",
                      "2026-04-09",
                      "09011112222",
                      "accepted",
                      null,
                      null)))
          .isEqualTo("23514");
    }
    assertThat(
            sqlState(() ->
                order(
                    owner,
                    "O000005",
                    "K5",
                    "2026-04-10",
                    "2026-04-09",
                    "09011112222",
                    "shipped",
                    null,
                    null)))
        .isEqualTo("23514");
    assertThat(
            order(
                owner,
                "O000006",
                "K6",
                "2026-04-10",
                "2026-04-09",
                "09011112222",
                "shipped",
                "2026-04-09",
                null))
        .isEqualTo(1);
    assertThat(
            sqlState(() ->
                order(
                    owner,
                    "O000007",
                    "K7",
                    "2026-04-10",
                    "2026-04-09",
                    "09011112222",
                    "accepted",
                    "2026-04-09",
                    null)))
        .isEqualTo("23514");
    assertThat(
            sqlState(() ->
                order(
                    owner,
                    "O000008",
                    "K8",
                    "2026-04-10",
                    "2026-04-09",
                    "09011112222",
                    "could-not-ship",
                    null,
                    null)))
        .isEqualTo("23514");
    assertThat(
            sqlState(() ->
                order(
                    owner,
                    "O000009",
                    "K9",
                    "2026-04-10",
                    "2026-04-09",
                    "09011112222",
                    "unknown",
                    null,
                    null)))
        .isEqualTo("23514");
  }

  @Test
  @DisplayName("同じ確定の鍵は、2 回入らない")
  void submissionKeyIsUnique() {
    var owner = database.asOwner();
    order(
        owner,
        "O000101",
        "SAME",
        "2026-04-10",
        "2026-04-09",
        "09011112222",
        "accepted",
        null,
        null);

    assertThat(
            sqlState(() ->
                order(
                    owner,
                    "O000102",
                    "SAME",
                    "2026-04-10",
                    "2026-04-09",
                    "09011112222",
                    "accepted",
                    null,
                    null)))
        .isEqualTo("23505");
  }

  @Test
  @DisplayName("使える得意先のメールアドレスは重ならない。個人情報を消した後は空になり、重なりに数えない")
  void emailIsUniqueAmongUsable() {
    var owner = database.asOwner();
    var insert =
        "INSERT INTO customer (customer_id, name, email, password_proof, created_at)"
            + " VALUES (:id, '氏名', 'dup@example.com', 'proof', now())";
    owner.sql(insert).param("id", "11111111111111111111111111111111").update();

    assertThat(
            sqlState(
                () -> owner.sql(insert).param("id", "22222222222222222222222222222222").update()))
        .isEqualTo("23505");

    owner
        .sql(
            "UPDATE customer SET name = NULL, email = NULL, password_proof = NULL, is_active = false,"
                + " anonymized_at = now() WHERE customer_id = '11111111111111111111111111111111'")
        .update();
    assertThat(owner.sql(insert).param("id", "22222222222222222222222222222222").update())
        .isEqualTo(1);
  }

  @Test
  @DisplayName("得意先は、仮のパスワードと期限が組で入る。個人情報の消去は同じ更新で全部を空にする")
  void customerKeepsPairs() {
    var owner = database.asOwner();

    assertThat(
            sqlState(() ->
                owner
                    .sql(
                        "INSERT INTO customer (customer_id, name, email, password_proof, is_temporary, created_at)"
                            + " VALUES ('33333333333333333333333333333333', 'x', 'x@example.com', 'p', true, now())")
                    .update()))
        .isEqualTo("23514");
    assertThat(
            sqlState(() ->
                owner
                    .sql(
                        "INSERT INTO customer (customer_id, name, email, password_proof, anonymized_at, created_at)"
                            + " VALUES ('44444444444444444444444444444444', 'x', 'y@example.com', 'p', now(), now())")
                    .update()))
        .isEqualTo("23514");
  }

  @Test
  @DisplayName("アプリの利用者は、得意先と受注を消せず、受注の材料は更新できない。下書きと状態は消せる")
  void appGrantsAreNarrow() {
    var app = database.asApp();

    assertThat(sqlState(() -> app.sql("DELETE FROM customer").update())).isEqualTo("42501");
    assertThat(sqlState(() -> app.sql("DELETE FROM shop_order").update())).isEqualTo("42501");
    assertThat(sqlState(() -> app.sql("UPDATE shop_order_material SET quantity = 2").update()))
        .isEqualTo("42501");
    assertThat(app.sql("DELETE FROM order_draft").update()).isGreaterThanOrEqualTo(0);
    assertThat(app.sql("DELETE FROM customer_session").update()).isGreaterThanOrEqualTo(0);
    assertThat(app.sql("DELETE FROM customer_login_attempt").update()).isGreaterThanOrEqualTo(0);
    assertThat(app.sql("SELECT nextval('order_number_seq')").query(Long.class).single())
        .isPositive();
  }

  @Test
  @DisplayName("下書きは商品がなくても入る。外の鍵は得意先だけ")
  void draftHasNoProductKey() {
    var owner = database.asOwner();

    assertThat(
            owner
                .sql(
                    "INSERT INTO order_draft (customer_id, product_code, updated_at)"
                        + " VALUES (:id, 'NOPE', now())")
                .param("id", CUSTOMER_ID)
                .update())
        .isEqualTo(1);
    assertThat(
            sqlState(() ->
                owner
                    .sql(
                        "INSERT INTO order_draft (customer_id, updated_at)"
                            + " VALUES ('55555555555555555555555555555555', now())")
                    .update()))
        .isEqualTo("23503");
  }
}
