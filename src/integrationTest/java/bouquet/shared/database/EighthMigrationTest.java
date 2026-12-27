package bouquet.shared.database;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bouquet.testing.TestDatabase;
import java.sql.DriverManager;
import java.sql.SQLException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

@Tag("u8")
@DisplayName("番号 8 の表の変更（NFR14.11、NFR2.29、NFR3.51、NFR4.16、NFR3.52、BR48.1）")
class EighthMigrationTest {
  private static int count(JdbcClient jdbc, String sql) {
    return jdbc.sql(sql).query(Integer.class).single();
  }

  private static TestDatabase atVersionSeven() {
    var target = TestDatabase.empty();
    TestDatabase.flywayTo(target.ownerDataSource(), "7").migrate();
    return target;
  }

  @Test
  @DisplayName("版 7 から上げると 1 件だけ適用し、続けても 0 件")
  void appliesOnceOverSeventh() {
    var target = atVersionSeven();
    var migration = new DatabaseMigration(target.ownerDataSource(), TestDatabase.BACKUP_PASSWORD);

    assertThat(migration.migrate()).isEqualTo(1);
    assertThat(migration.migrate()).isZero();
  }

  @Test
  @DisplayName("表は 24 になり、service_state は 1 行で休止なし。2 行目と別の名前の行は CHECK で入らない")
  void addsServiceState() {
    var database = TestDatabase.migrated();
    var owner = database.asOwner();

    assertThat(
            count(
                owner,
                "SELECT count(*) FROM information_schema.tables WHERE table_schema = 'public'"
                    + " AND table_name <> 'flyway_schema_history' AND table_type = 'BASE TABLE'"))
        .isEqualTo(24);
    assertThat(count(owner, "SELECT count(*) FROM service_state")).isEqualTo(1);
    assertThat(
            owner
                .sql("SELECT is_suspended FROM service_state WHERE service_state_id = 'service'")
                .query(Boolean.class)
                .single())
        .isFalse();
    assertThatThrownBy(() ->
            owner.sql("INSERT INTO service_state (service_state_id) VALUES ('other')").update())
        .hasMessageContaining("service_state");
    assertThatThrownBy(
            () -> owner.sql("UPDATE service_state SET is_suspended = true, reason = NULL").update())
        .hasMessageContaining("service_state");
    assertThatThrownBy(() -> owner.sql("UPDATE service_state SET reason = 'other'").update())
        .hasMessageContaining("service_state");
  }

  @Test
  @DisplayName("部分索引 4 つが有効で、決めた部分の条件を持つ")
  void createsFourPartialIndexes() {
    var database = TestDatabase.migrated();
    var owner = database.asOwner();
    var names =
        new String[] {
          "shop_order_unerased_shipped_idx",
          "shop_order_unerased_other_idx",
          "operation_entry_personal_order_idx",
          "operation_entry_personal_customer_idx"
        };

    for (var name : names) {
      assertThat(
              owner
                  .sql("SELECT indisvalid FROM pg_index WHERE indexrelid = to_regclass(:name)")
                  .param("name", name)
                  .query(Boolean.class)
                  .optional())
          .as(name)
          .contains(true);
    }
    assertThat(definition(owner, "shop_order_unerased_shipped_idx"))
        .contains("shipped_on", "order_number", "anonymized_at IS NULL", "'shipped'");
    assertThat(definition(owner, "shop_order_unerased_other_idx"))
        .contains("delivery_date", "order_number", "anonymized_at IS NULL", "<> 'shipped'");
    assertThat(definition(owner, "operation_entry_personal_order_idx"))
        .contains("(order_number)", "personal_content IS NOT NULL", "order_number IS NOT NULL");
    assertThat(definition(owner, "operation_entry_personal_customer_idx"))
        .contains("(customer_id)", "personal_content IS NOT NULL", "customer_id IS NOT NULL");
  }

  private static String definition(JdbcClient owner, String name) {
    return owner
        .sql(
            "SELECT pg_get_expr(indpred, indrelid) || ' / ' || pg_get_indexdef(indexrelid)"
                + " FROM pg_index WHERE indexrelid = to_regclass(:name)")
        .param("name", name)
        .query(String.class)
        .single();
  }

  @Test
  @DisplayName("bouquet_backup は、ログインでき、接続数の上限 3 で、読み取りだけを持つ。書けない")
  void backupRoleIsReadOnly() throws SQLException {
    var database = TestDatabase.migrated();
    var owner = database.asOwner();

    var role =
        owner
            .sql(
                "SELECT rolcanlogin, rolconnlimit, rolsuper, rolcreatedb, rolcreaterole, rolreplication"
                    + " FROM pg_roles WHERE rolname = 'bouquet_backup'")
            .query((row, number) ->
                new boolean[] {
                  row.getBoolean(1),
                  row.getInt(2) == 3,
                  row.getBoolean(3),
                  row.getBoolean(4),
                  row.getBoolean(5),
                  row.getBoolean(6)
                })
            .single();
    assertThat(role).containsExactly(true, true, false, false, false, false);
    assertThat(
            owner
                .sql("SELECT pg_has_role('bouquet_backup', 'pg_read_all_data', 'member')")
                .query(Boolean.class)
                .single())
        .isTrue();
    assertThat(
            owner
                .sql(
                    "SELECT has_database_privilege('bouquet_backup', current_database(), 'CONNECT')")
                .query(Boolean.class)
                .single())
        .isTrue();
    var backup = JdbcClient.create(database.backupDataSource());
    assertThat(count(backup, "SELECT count(*) FROM service_state")).isEqualTo(1);
    assertThat(count(backup, "SELECT count(*) FROM operation_entry")).isZero();
    assertThatThrownBy(() -> backup.sql("UPDATE service_state SET is_suspended = false").update())
        .hasMessageContaining("permission denied");
    assertThatThrownBy(() -> backup.sql("DELETE FROM operation_entry").update())
        .hasMessageContaining("permission denied");
    try (var connection =
        DriverManager.getConnection(
            database.url(), "bouquet_backup", TestDatabase.BACKUP_PASSWORD)) {
      assertThat(connection.isValid(2)).isTrue();
    }
  }

  @Test
  @DisplayName("bouquet_app は service_state を読み書きできるが、消せない")
  void appRolePrivilegesOnServiceState() {
    var app = TestDatabase.migrated().asApp();

    assertThat(count(app, "SELECT count(*) FROM service_state")).isEqualTo(1);
    assertThat(app.sql("UPDATE service_state SET changed_at = now()").update()).isEqualTo(1);
    assertThatThrownBy(() -> app.sql("DELETE FROM service_state").update())
        .hasMessageContaining("permission denied");
  }

  @Test
  @DisplayName("bouquet_app は操作の記録の personal_content と anonymized_at だけを更新でき、content は更新できない")
  void appRoleColumnPrivilegesOnOperationEntry() {
    var database = TestDatabase.migrated();
    database
        .asOwner()
        .sql(
            "INSERT INTO operation_entry (entry_id, occurred_at, actor_kind, operation_kind,"
                + " target_kind, target_id, content, personal_content)"
                + " VALUES ('E1', now(), 'system', 'x.y', 'x', 'x', '内容', '個人')")
        .update();
    var app = database.asApp();

    assertThat(
            app.sql(
                    "UPDATE operation_entry SET personal_content = NULL, anonymized_at = now()"
                        + " WHERE entry_id = 'E1'")
                .update())
        .isEqualTo(1);
    assertThatThrownBy(() ->
            app.sql("UPDATE operation_entry SET content = '書き換え' WHERE entry_id = 'E1'").update())
        .hasMessageContaining("permission denied");
    assertThatThrownBy(() -> app.sql("UPDATE operation_entry SET staff_id = 'x'").update())
        .hasMessageContaining("permission denied");
    assertThatThrownBy(() -> app.sql("DELETE FROM operation_entry").update())
        .hasMessageContaining("permission denied");
  }

  @Test
  @DisplayName("V8 がもう一度動いても失敗せず、休止の行は元の値のまま。使い手の作成も重ならない（U8 より前の控えを戻したときの形）")
  void rerunningV8IsHarmless() {
    var database = TestDatabase.migrated();
    var owner = database.asOwner();
    owner.sql("UPDATE service_state SET is_suspended = true, reason = 'restore-redo'").update();
    owner.sql("DELETE FROM flyway_schema_history WHERE version = '8'").update();

    var applied =
        new DatabaseMigration(database.ownerDataSource(), TestDatabase.BACKUP_PASSWORD).migrate();

    assertThat(applied).isEqualTo(1);
    assertThat(count(owner, "SELECT count(*) FROM service_state")).isEqualTo(1);
    assertThat(count(owner, "SELECT count(*) FROM service_state WHERE is_suspended")).isEqualTo(1);
    assertThat(count(owner, "SELECT count(*) FROM pg_roles WHERE rolname = 'bouquet_backup'"))
        .isEqualTo(1);
    assertThat(
            count(
                owner,
                "SELECT count(*) FROM pg_index WHERE indisvalid AND indexrelid = to_regclass('shop_order_unerased_shipped_idx')"))
        .isEqualTo(1);
  }

  @Test
  @DisplayName("移行のたびに bouquet_backup のパスワードが置き換わる。古い値ではログインできない")
  void passwordFollowsTheReplacementValue() {
    var database = TestDatabase.migrated();
    var other = "0123456789abcdef".repeat(3);

    var applied = new DatabaseMigration(database.ownerDataSource(), other).migrate();

    assertThat(applied).isZero();
    assertThatThrownBy(() ->
            DriverManager.getConnection(
                database.url(), "bouquet_backup", TestDatabase.BACKUP_PASSWORD))
        .isInstanceOf(SQLException.class);
    try (var connection = DriverManager.getConnection(database.url(), "bouquet_backup", other)) {
      assertThat(connection.isValid(2)).isTrue();
    } catch (SQLException e) {
      throw new AssertionError(e);
    }
  }

  @Test
  @DisplayName("形の悪い値では、bouquet_backup のパスワードは設定されない（Java の前の確かめ）")
  void badShapeLeavesThePasswordAlone() {
    var database = TestDatabase.migrated();

    assertThatThrownBy(() -> new DatabaseMigration(database.ownerDataSource(), "short").migrate())
        .hasMessageContaining("DB_BACKUP_PASSWORD");
    try (var connection =
        DriverManager.getConnection(
            database.url(), "bouquet_backup", TestDatabase.BACKUP_PASSWORD)) {
      assertThat(connection.isValid(2)).isTrue();
    } catch (SQLException e) {
      throw new AssertionError(e);
    }
  }
}
