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
import org.springframework.jdbc.core.simple.JdbcClient;

@Tag("u3")
@DisplayName("番号 3 の表の変更（NFR7.8、NFR2.8、NFR14.6）")
class ThirdMigrationTest {
  private static final String LOT =
      """
      INSERT INTO stock_lot (lot_id, item_code, arrival_date, expiry_date, received_quantity,
          remaining_quantity, origin, purchase_number)
        VALUES ('L1', 'BA001', '2026-04-01', '2026-04-04', 100, 100, 'purchase', 'P1')
      """;

  private static final String CHANGE =
      """
      INSERT INTO stock_change (stock_change_id, lot_id, kind, quantity, quantity_before,
          quantity_after, business_date, staff_id, recorded_at, submission_key)
        VALUES (:id, 'L1', 'disposed', -1, 100, 99, '2026-04-02', 'sato', now(), :key)
      """;

  private static TestDatabase database;

  @BeforeAll
  static void prepare() {
    database = TestDatabase.migrated();
    Fixtures.item(database.asOwner(), "BA001", 3);
    database.asOwner().sql(LOT).update();
  }

  private static void insertChange(JdbcClient jdbc, String id, String key) {
    jdbc.sql(CHANGE).param("id", id).param("key", key).update();
  }

  @Test
  @DisplayName("Unit 2 の表とデータに当てても、中身が残り、2 回続けても変わらない。印は空のまま残る")
  void addsToSecondVersion() {
    var target = TestDatabase.empty();
    Flyway.configure().dataSource(target.ownerDataSource()).target("2").load().migrate();
    var owner = target.asOwner();
    Fixtures.item(owner, "BA001", 3);
    owner.sql(LOT).update();
    owner
        .sql(
            """
            INSERT INTO stock_change (stock_change_id, lot_id, kind, quantity, quantity_before,
                quantity_after, business_date, staff_id, recorded_at)
              VALUES ('C1', 'L1', 'received', 100, 0, 100, '2026-04-01', 'sato', now())
            """)
        .update();
    var migration = new DatabaseMigration(target.ownerDataSource());

    // 番号 3 と 4 の 2 つ（Unit 4 で番号 4 が足されたため、1 から 2 に直した）。
    // 番号 3、4、5 の 3 つ（Unit 5 で番号 5 が足されたため、2 から 3 に直した）。
    // 番号 3、4、5、6 の 4 つ（Unit 6 で番号 6 が足されたため、3 から 4 に直した）。
    assertThat(migration.migrate()).isEqualTo(5);
    assertThat(migration.migrate()).isZero();

    assertThat(owner.sql("SELECT kind, submission_key FROM stock_change").query().singleRow())
        .containsEntry("kind", "received")
        .containsEntry("submission_key", null);
    assertThat(owner.sql("SELECT remaining_quantity FROM stock_lot").query(Integer.class).single())
        .isEqualTo(100);
  }

  @Test
  @DisplayName("印は空でもよく、空の行は何件でも置ける。空でない印は一意で、空の文字列は置けない")
  void keepsSubmissionKeyUnique() {
    var owner = database.asOwner();
    insertChange(owner, "N1", null);
    insertChange(owner, "N2", null);
    insertChange(owner, "K1", "key-1");

    assertThat(sqlState(() -> insertChange(owner, "K2", "key-1"))).isEqualTo("23505");
    assertThat(sqlState(() -> insertChange(owner, "E1", ""))).isEqualTo("23514");
    assertThat(
            owner
                .sql("SELECT count(*) FROM stock_change WHERE submission_key IS NULL")
                .query(Integer.class)
                .single())
        .isGreaterThanOrEqualTo(2);
  }

  @Test
  @DisplayName("ふだんの使い手は、増減を印つきで足せるが、変えも消しもできない")
  void appUserOnlyAppends() {
    var app = database.asApp();
    insertChange(app, "A1", "key-app");

    assertThat(sqlState(() -> app.sql("UPDATE stock_change SET submission_key = 'x'").update()))
        .isEqualTo("42501");
    assertThat(sqlState(() -> app.sql("DELETE FROM stock_change").update())).isEqualTo("42501");
    assertThat(app.sql("UPDATE stock_lot SET remaining_quantity = 99, version = 2").update())
        .isEqualTo(1);
    app.sql("UPDATE stock_lot SET remaining_quantity = 100, version = 1").update();
  }

  @Test
  @DisplayName("読みの索引が、足されている")
  void createsReadIndexes() {
    var indexes =
        database
            .asOwner()
            .sql(
                "SELECT indexname FROM pg_indexes WHERE schemaname = 'public'"
                    + " AND tablename IN ('stock_lot', 'stock_change')")
            .query(String.class)
            .list();

    assertThat(indexes)
        .contains(
            "stock_change_submission_key_idx",
            "stock_lot_arrival_remaining_idx",
            "stock_lot_arrival_idx",
            "stock_lot_expiry_idx",
            "stock_change_date_idx",
            "stock_change_kind_date_idx");
  }

  @Test
  @DisplayName("足した索引の定義は、残りが 1 以上のものと、空でない印だけを対象にする")
  void definesPartialIndexes() {
    var definitions =
        database
            .asOwner()
            .sql(
                "SELECT indexdef FROM pg_indexes WHERE schemaname = 'public' AND indexname IN"
                    + " ('stock_change_submission_key_idx', 'stock_lot_arrival_remaining_idx',"
                    + " 'stock_lot_expiry_idx')")
            .query(String.class)
            .list();

    assertThat(definitions).hasSize(3);
    assertThat(definitions)
        .anyMatch(one -> one.contains("UNIQUE") && one.contains("submission_key IS NOT NULL"));
    assertThat(definitions).filteredOn(one -> one.contains("remaining_quantity > 0")).hasSize(2);
  }

  private static String sqlState(Runnable work) {
    var cause = NestedExceptionUtils.getRootCause(catchThrowable(work::run));
    return cause instanceof SQLException e ? e.getSQLState() : String.valueOf(cause);
  }
}
