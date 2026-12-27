package bouquet.shared.database;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.testing.Fixtures;
import bouquet.testing.TestDatabase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u7")
@DisplayName("番号 7 の表の変更（NFR14.10、NFR2.24、NFR2.25）")
class SeventhMigrationTest {
  private static String indexDefinition(TestDatabase database, String name) {
    return database
        .asOwner()
        .sql(
            "SELECT pg_get_expr(indpred, indrelid) || ' / ' || pg_get_indexdef(indexrelid)"
                + " FROM pg_index WHERE indexrelid = to_regclass(:name)")
        .param("name", name)
        .query(String.class)
        .optional()
        .orElse("");
  }

  @Test
  @DisplayName("版 6 から上げると 1 件だけ適用し、続けても 0 件。表の数と権限は変わらない")
  void appliesOnceOverSixth() {
    var target = TestDatabase.empty();
    TestDatabase.flywayTo(target.ownerDataSource(), "6").migrate();
    var owner = target.asOwner();
    Fixtures.item(owner, "BA001", 3);
    var tablesBefore =
        owner
            .sql("SELECT count(*) FROM information_schema.tables WHERE table_schema = 'public'")
            .query(Integer.class)
            .single();
    var grantsBefore =
        owner
            .sql(
                "SELECT count(*) FROM information_schema.role_table_grants"
                    + " WHERE grantee = 'bouquet_app'")
            .query(Integer.class)
            .single();
    // 番号 8 の表の変更があるため、番号 7 を上限にして上げる。
    var migration = TestDatabase.flywayTo(target.ownerDataSource(), "7");

    assertThat(migration.migrate().migrationsExecuted).isEqualTo(1);
    assertThat(migration.migrate().migrationsExecuted).isZero();

    assertThat(
            owner
                .sql("SELECT count(*) FROM information_schema.tables WHERE table_schema = 'public'")
                .query(Integer.class)
                .single())
        .isEqualTo(tablesBefore);
    assertThat(
            owner
                .sql(
                    "SELECT count(*) FROM information_schema.role_table_grants"
                        + " WHERE grantee = 'bouquet_app'")
                .query(Integer.class)
                .single())
        .isEqualTo(grantsBefore);
    assertThat(
            owner
                .sql("SELECT count(*) FROM item WHERE item_code = 'BA001'")
                .query(Integer.class)
                .single())
        .isEqualTo(1);
  }

  @Test
  @DisplayName("出荷できずの索引と、受注番号つきの増減の索引が、有効で、決めた部分の条件を持つ")
  void createsBothIndexes() {
    var database = TestDatabase.migrated();

    var couldNotShip = indexDefinition(database, "shop_order_could_not_ship_idx");
    var changeOrder = indexDefinition(database, "stock_change_order_idx");

    assertThat(couldNotShip).contains("could_not_ship_on", "order_number", "could-not-ship");
    assertThat(changeOrder).contains("(order_number)", "IS NOT NULL");
    assertThat(
            database
                .asOwner()
                .sql(
                    "SELECT count(*) FROM pg_index WHERE indisvalid AND indexrelid IN"
                        + " (to_regclass('shop_order_could_not_ship_idx'),"
                        + " to_regclass('stock_change_order_idx'))")
                .query(Integer.class)
                .single())
        .isEqualTo(2);
  }

  @Test
  @DisplayName("アプリの利用者は、移行の履歴を読めて、版 7 が成功と見える。履歴は書き換えられない（HealthProbe と上げた後の確かめの前提）")
  void appUserCanReadTheHistory() {
    var database = TestDatabase.migrated();
    var app = database.asApp();

    assertThat(
            app.sql("SELECT count(*) FROM flyway_schema_history WHERE version = '7' AND success")
                .query(Integer.class)
                .single())
        .isEqualTo(1);
    org.assertj.core.api.Assertions.assertThatThrownBy(
            () -> app.sql("DELETE FROM flyway_schema_history WHERE version = '7'").update())
        .hasMessageContaining("permission denied");
  }

  @Test
  @DisplayName("表は 23 のまま。新しい列も表も足さない")
  void addsNoTable() {
    // 番号 8 の表の変更が表を足すため、番号 7 までで確かめる（番号 7 の意味は変わらない）。
    var database = TestDatabase.empty();
    TestDatabase.flywayTo(database.ownerDataSource(), "7").migrate();

    assertThat(
            database
                .asOwner()
                .sql(
                    "SELECT count(*) FROM information_schema.tables"
                        + " WHERE table_schema = 'public' AND table_name <> 'flyway_schema_history'"
                        + " AND table_type = 'BASE TABLE'")
                .query(Integer.class)
                .single())
        .isEqualTo(23);
  }
}
