package com.bouquet;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.testing.DatabaseTest;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** U1 の形のデータベースが、データを残したまま U2 の形になり、U1 の版に戻しても動くことを確かめます（NFR8.14）。 */
@Tag("u2")
class UpgradeTest extends DatabaseTest {

  private static final String[] U1_SCRIPTS = {
    "V1__accounts.sql", "V2__catalog.sql", "V3__ordering.sql"
  };

  private static final List<String> FILLED_TABLES =
      List.of(
          "accounts.customer",
          "accounts.staff_member",
          "accounts.staff_role",
          "accounts.login_session",
          "ordering.customer_order");

  @Autowired private Environment environment;

  @TempDir private Path scripts;

  private DriverManagerDataSource database;
  private JdbcTemplate upgraded;

  @BeforeEach
  void U1_の形のデータベースを別に作る() throws IOException {
    jdbc.execute("create database upgrade_test");
    database =
        new DriverManagerDataSource(
            environment
                .getRequiredProperty("spring.datasource.url")
                .replaceFirst("/[^/]+$", "/upgrade_test"),
            environment.getRequiredProperty("spring.datasource.username"),
            environment.getRequiredProperty("spring.datasource.password"));
    upgraded = new JdbcTemplate(database);
    for (String script : U1_SCRIPTS) {
      try (InputStream content = getClass().getResourceAsStream("/db/migration/" + script)) {
        Files.copy(content, scripts.resolve(script));
      }
    }
    u1Version().migrate();
    insertStaffAsU1("staff@example.com");
    insertOtherRows();
  }

  @AfterEach
  void 別に作ったデータベースを消す() {
    jdbc.execute("drop database upgrade_test with (force)");
  }

  @Test
  void 会員とスタッフとログインと受注が_そのまま読める() {
    List<String> before = rows();

    assertThat(u2Version().migrate().migrationsExecuted).isEqualTo(1);

    assertThat(rows()).isEqualTo(before).hasSize(5);
  }

  @Test
  void 今いるスタッフは_有効になる() {
    u2Version().migrate();

    assertThat(upgraded.queryForList("select active from accounts.staff_member", Boolean.class))
        .containsExactly(true);
  }

  @Test
  void 前の版に戻しても_表の手順が止まらず_スタッフを登録できる() {
    u2Version().migrate();

    assertThat(u1Version().migrate().migrationsExecuted).isZero();
    insertStaffAsU1("another@example.com");

    assertThat(
            upgraded.queryForObject(
                "select active from accounts.staff_member where email = 'another@example.com'",
                Boolean.class))
        .isTrue();
  }

  private Flyway u1Version() {
    return Flyway.configure()
        .dataSource(database)
        .locations("filesystem:" + scripts.toAbsolutePath())
        .load();
  }

  private Flyway u2Version() {
    return Flyway.configure()
        .dataSource(database)
        .locations("classpath:db/migration")
        .target("4")
        .load();
  }

  /** U2 で足した項目を除いた、すべての行です。 */
  private List<String> rows() {
    List<String> rows = new ArrayList<>();
    for (String table : FILLED_TABLES) {
      rows.addAll(
          upgraded.queryForList(
              "select (to_jsonb(t) - 'active')::text from %s t".formatted(table), String.class));
    }
    return rows;
  }

  private void insertStaffAsU1(String email) {
    upgraded.update(
        "insert into accounts.staff_member (name, email, password_hash) values ('例 花子', ?, 'x')",
        email);
  }

  private void insertOtherRows() {
    upgraded.update("insert into accounts.staff_role (staff_id, role) values (1, 'FLORIST')");
    upgraded.update(
        """
        insert into accounts.customer (name, email, phone, password_hash)
        values ('例 太郎', 'taro@example.com', '000-0000-0001', 'x')
        """);
    upgraded.update(
        """
        insert into accounts.login_session (session_id, account_kind, account_id, last_activity_at)
        values (repeat('a', 64), 'CUSTOMER', 1, '2026-12-21T10:00:00+09:00')
        """);
    upgraded.update(
        """
        insert into ordering.customer_order (
          order_number, channel, status, received_at, submission_key, customer_id, orderer_name,
          orderer_phone, bouquet_id, bouquet_name, price, delivery_date, shipping_date,
          recipient_name, recipient_address, recipient_phone)
        values (1, 'WEB', 'ACCEPTED', '2026-12-21T10:00:00+09:00', 'key', 1, '例 太郎',
          '000-0000-0001', 1, '記念日のバラ', 5000, '2026-12-25', '2026-12-24', '例 花子',
          '東京都例区例町 1-2-3', '000-0000-0002')
        """);
  }
}
