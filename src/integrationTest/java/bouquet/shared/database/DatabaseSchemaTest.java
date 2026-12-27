package bouquet.shared.database;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

import bouquet.shared.StartupException;
import bouquet.testing.TestDatabase;
import java.sql.SQLException;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.NestedExceptionUtils;

@Tag("u1")
@DisplayName("表の形と権限（NFR3.1、NFR9.3、NFR14.2、BR7.2）")
class DatabaseSchemaTest {
  private static TestDatabase database;

  @BeforeAll
  static void prepare() {
    database = TestDatabase.migrated();
    database.asOwner().sql(EXAMPLES).update();
  }

  private static final String EXAMPLES =
      """
      INSERT INTO supplier (supplier_id, name, contact, updated_by, updated_at)
        VALUES ('S1', '花の市場', '03-1111-1111', 'sato', now());
      INSERT INTO item (item_code, name, supplier_id, shelf_life_days, lead_time_days, purchase_unit,
          updated_by, updated_at)
        VALUES ('BA001', 'バラ 赤', 'S1', 3, 2, 100, 'sato', now());
      INSERT INTO product (product_code, name, description, price_including_tax, updated_by, updated_at)
        VALUES ('HT001', '春のブーケ', '', 3300, 'sato', now());
      INSERT INTO product_recipe_line (product_code, line_no, item_code, quantity)
        VALUES ('HT001', 1, 'BA001', 4);
      INSERT INTO staff_member (staff_id, name, is_admin, password_proof, is_temporary)
        VALUES ('sato', '佐藤', true, 'x', false);
      INSERT INTO stock_lot (lot_id, item_code, arrival_date, expiry_date, received_quantity,
          remaining_quantity, origin, purchase_number)
        VALUES ('L1', 'BA001', '2026-03-31', '2026-04-03', 180, 180, 'purchase', 'P1');
      INSERT INTO stock_change (stock_change_id, lot_id, kind, quantity, quantity_before, quantity_after,
          business_date, recorded_at)
        VALUES ('C1', 'L1', 'received', 180, 0, 180, '2026-03-31', now());
      INSERT INTO planned_use (planned_use_id, order_number, item_code, ship_date, quantity)
        VALUES ('U1', 'O1', 'BA001', '2026-04-01', 50);
      INSERT INTO planned_arrival (purchase_number, item_code, expected_arrival_date, quantity)
        VALUES ('P2', 'BA001', '2026-04-01', 300);
      INSERT INTO operation_entry (entry_id, occurred_at, actor_kind, staff_id, operation_kind,
          target_kind, target_id, content)
        VALUES ('E1', now(), 'staff', 'sato', '仕入先の登録', '仕入先', 'S1', '名称: 花の市場');
      """;

  @Test
  @DisplayName(
      "空の PostgreSQL 18 に、計画した 24 の表ができる（Unit 5 で得意先と受注まわりの 6 つを、Unit 6 で履歴の 1 つを、Unit 8 で休止の 1 つを足した）")
  void createsAllTables() {
    var tables =
        database
            .asOwner()
            .sql(
                "SELECT table_name FROM information_schema.tables"
                    + " WHERE table_schema = 'public' AND table_name <> 'flyway_schema_history'")
            .query(String.class)
            .list();

    assertThat(tables)
        .containsExactlyInAnyOrder(
            "supplier",
            "item",
            "product",
            "product_recipe_line",
            "staff_member",
            "login_session",
            "stock_lot",
            "stock_change",
            "planned_use",
            "planned_arrival",
            "operation_entry",
            "health_probe",
            "product_photo",
            "shop_contact",
            "purchase_order",
            "purchase_number_counter",
            "customer",
            "customer_session",
            "customer_login_attempt",
            "shop_order",
            "shop_order_material",
            "order_draft",
            "order_delivery_change",
            "service_state");
  }

  @Test
  @DisplayName("2 回続けて動かしても、表とデータは変わらない")
  void migratingTwiceChangesNothing() {
    var target = TestDatabase.empty();
    var migration = new DatabaseMigration(target.ownerDataSource(), TestDatabase.BACKUP_PASSWORD);

    assertThat(migration.migrate()).isPositive();
    target.asOwner().sql(EXAMPLES).update();
    assertThat(migration.migrate()).isZero();

    assertThat(target.asOwner().sql("SELECT name FROM item").query(String.class).list())
        .containsExactly("バラ 赤");
  }

  @Test
  @DisplayName("コードにない新しい変更が保存場所にあっても、起動できる")
  void acceptsNewerDatabase() {
    var target = TestDatabase.migrated();
    target
        .asOwner()
        .sql(
            """
            INSERT INTO flyway_schema_history (installed_rank, version, description, type, script,
                installed_by, execution_time, success)
              VALUES (999, '999', 'later', 'SQL', 'V999__later.sql', 'bouquet_owner', 1, true)
            """)
        .update();

    assertThatCode(() -> new DatabaseMigration(target.appDataSource()).verify())
        .doesNotThrowAnyException();
  }

  @Test
  @DisplayName("コードにある変更が済んでいなければ、直し方を示して起動しない")
  void rejectsOlderDatabase() {
    var target = TestDatabase.empty();

    assertThatThrownBy(() -> new DatabaseMigration(target.appDataSource()).verify())
        .isInstanceOf(StartupException.class)
        .hasMessageContaining("./bouquet");
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "UPDATE operation_entry SET content = 'x'",
        "DELETE FROM operation_entry",
        "TRUNCATE operation_entry",
        "UPDATE stock_change SET quantity = 1",
        "DELETE FROM stock_change",
        "CREATE TABLE other (id integer)",
        "ALTER TABLE item ADD COLUMN memo text",
        "DROP TABLE item",
        "DELETE FROM staff_member",
      })
  @DisplayName("ふだんの使い手は、記録を変えも消しもできず、表の形も変えられない")
  void appUserCannot(String sql) {
    assertThat(sqlState(() -> database.asApp().sql(sql).update())).isEqualTo("42501");
  }

  @Test
  @DisplayName("ふだんの使い手は、記録を足すことと見ることができる")
  void appUserCanAppendAndRead() {
    database
        .asApp()
        .sql(
            """
            INSERT INTO operation_entry (entry_id, occurred_at, actor_kind, operation_kind,
                target_kind, target_id, content)
              VALUES ('E2', now(), 'system', '確認用のデータを消した', '単品', 'BA001', '0件')
            """)
        .update();

    assertThat(
            database
                .asApp()
                .sql("SELECT content FROM operation_entry WHERE entry_id = 'E2'")
                .query(String.class)
                .single())
        .isEqualTo("0件");
    assertThat(
            database
                .asApp()
                .sql("UPDATE health_probe SET checked_at = now() WHERE id = 1")
                .update())
        .isEqualTo(1);
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      textBlock =
          """
          同じ単品コード | INSERT INTO item SELECT * FROM item
          小文字のコード | UPDATE item SET item_code = 'ba001'
          21文字のコード | UPDATE item SET item_code = 'ABCDEFGHIJKLMNOPQRSTU'
          空の名称 | UPDATE item SET name = ''
          51文字の名称 | UPDATE item SET name = repeat('花', 51)
          負の品質維持可能日数 | UPDATE item SET shelf_life_days = -1
          366日の発注リードタイム | UPDATE item SET lead_time_days = 366
          0の購入単位数 | UPDATE item SET purchase_unit = 0
          ない仕入先 | UPDATE item SET supplier_id = 'NONE'
          101文字の連絡先 | UPDATE supplier SET contact = repeat('1', 101)
          1000001円 | UPDATE product SET price_including_tax = 1000001
          0本の構成 | UPDATE product_recipe_line SET quantity = 0
          構成の同じ単品 | INSERT INTO product_recipe_line VALUES ('HT001', 2, 'BA001', 1)
          失敗6回 | UPDATE staff_member SET failed_count = 6
          期限のない仮のパスワード | UPDATE staff_member SET is_temporary = true
          負の残り | UPDATE stock_lot SET remaining_quantity = -1
          発注番号のない入荷分 | UPDATE stock_lot SET purchase_number = NULL
          入荷日より前の期限 | UPDATE stock_lot SET expiry_date = '2026-03-30'
          合わない増減 | UPDATE stock_change SET quantity_after = 181
          ない種類 | UPDATE stock_change SET kind = 'lost'
          0本の使用予定 | UPDATE planned_use SET quantity = 0
          同じ注文と単品 | INSERT INTO planned_use VALUES ('U2', 'O1', 'BA001', '2026-04-02', 1)
          同じ発注番号 | INSERT INTO planned_arrival VALUES ('P2', 'BA001', '2026-04-02', 1)
          担当者のいない担当者の記録 | UPDATE operation_entry SET staff_id = NULL WHERE entry_id = 'E1'
          2行目の確かめ | INSERT INTO health_probe VALUES (2, now())
          """)
  @DisplayName("重なりと範囲の決まりが効く")
  void rejectsInvalidRow(String name, String sql) {
    assertThat(sqlState(() -> database.asOwner().sql(sql).update())).as(name).startsWith("23");
  }

  @Test
  @DisplayName("つなぎは 20 本で、空きを 5 秒、行を 5 秒、問い合わせを 10 秒まで待つ")
  void limitsConnectionsAndWaiting() {
    try (var pool = ConnectionPools.main(database.app())) {
      assertThat(pool.getMaximumPoolSize()).isEqualTo(20);
      assertThat(pool.getConnectionTimeout()).isEqualTo(5_000);
      assertThat(settingsOf(pool)).containsExactly("5s", "10s", "30s", "UTC");
    }
  }

  @Test
  @DisplayName("動いているかの確かめは、専用の 1 本を使う")
  void healthCheckUsesOwnConnection() {
    try (var pool = ConnectionPools.healthCheck(database.app())) {
      assertThat(pool.getMaximumPoolSize()).isEqualTo(1);
      assertThat(pool.getConnectionTimeout()).isLessThanOrEqualTo(2_000);
    }
  }

  private static List<String> settingsOf(javax.sql.DataSource pool) {
    return List.of(
            "lock_timeout", "statement_timeout", "idle_in_transaction_session_timeout", "TimeZone")
        .stream()
        .map(name ->
            org.springframework.jdbc.core.simple.JdbcClient.create(pool)
                .sql("SELECT current_setting(:name)")
                .param("name", name)
                .query(String.class)
                .single())
        .toList();
  }

  private static String sqlState(Runnable work) {
    var cause = NestedExceptionUtils.getRootCause(catchThrowable(work::run));
    return cause instanceof SQLException e ? e.getSQLState() : String.valueOf(cause);
  }
}
