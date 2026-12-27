package bouquet.demo;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.shared.database.DatabaseMigration;
import bouquet.shared.database.DatabaseSettings;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import bouquet.testing.WebClient;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

@Tag("demo")
@DisplayName("デモ環境の表の変更（使い手を作れない借り物の保存場所）")
class DemoMigrationTest {
  private static final String LOCATIONS = "bouquet.migration.locations";
  private static final Path DEMO_MIGRATION = Path.of("build/demo-migration");

  private final TestDatabase database = TestDatabase.empty();

  /** Heroku Postgres の使い手と同じ弱さ。使い手を作れず、データベースの持ち主でもあるだけ。 */
  private DriverManagerDataSource limitedOwner() {
    var superuser = database.asOwner();
    var suffix = TestDatabase.randomPassword().substring(0, 8);
    var role = "borrowed_" + suffix;
    var name = "borrowed_db_" + suffix;
    superuser
        .sql(
            "CREATE ROLE "
                + role
                + " LOGIN PASSWORD 'borrowed' NOSUPERUSER NOCREATEROLE NOCREATEDB")
        .update();
    superuser.sql("CREATE DATABASE " + name + " OWNER " + role).update();
    var url = database.url().replaceAll("/[^/]+$", "/" + name);
    return new DriverManagerDataSource(url, role, "borrowed");
  }

  @Test
  @DisplayName("ふだんの使い手がなくても、デモ用の変更ですべての表ができ、2 回目は何もしない")
  void migratesWithoutRoles() {
    var source = limitedOwner();
    System.setProperty(LOCATIONS, "filesystem:" + DEMO_MIGRATION.toAbsolutePath());
    try {
      var migration = new DatabaseMigration(source, TestDatabase.BACKUP_PASSWORD);
      assertThat(migration.migrate()).isEqualTo(8);
      assertThat(migration.migrate()).isZero();
      assertThatSchemaIsComplete(source);
      new DatabaseMigration(source).verify();
    } finally {
      System.clearProperty(LOCATIONS);
    }
  }

  @Test
  @DisplayName("使い手が 1 つだけの保存場所で、デモを起動でき、起動のたびに作り直せる（Heroku と同じ形）")
  void startsDemoWithSingleLogin(@TempDir Path work) {
    var source = limitedOwner();
    System.setProperty(LOCATIONS, "filesystem:" + DEMO_MIGRATION.toAbsolutePath());
    try {
      new DatabaseMigration(source, TestDatabase.BACKUP_PASSWORD).migrate();
      for (var start = 0; start < 2; start++) {
        try (var app =
            TestApp.web(
                new DatabaseSettings(source.getUrl(), DatabaseSettings.OWNER, "borrowed"),
                new TestClock("2026-04-01T01:00:00Z"),
                "spring.profiles.active=demo",
                "bouquet.database.login=" + source.getUsername(),
                "bouquet.log-directory=" + work.resolve("logs"),
                "bouquet.photo-directory=" + work.resolve("photos"),
                "bouquet.ledger.directory=" + work.resolve("ledger"),
                "bouquet.backup.directory=" + work.resolve("backups"))) {
          var login = app.get(DemoLogin.class);
          var response = new WebClient(app.port()).logIn(login.staffId(), login.password());
          assertThat(response.statusCode()).isEqualTo(303);
          assertThat(WebClient.locationOf(response)).isNotEqualTo("/password");
          assertThat(
                  JdbcClient.create(source)
                      .sql("SELECT count(*) FROM item")
                      .query(Integer.class)
                      .single())
              .isEqualTo(6);
        }
      }
    } finally {
      System.clearProperty(LOCATIONS);
    }
  }

  @Test
  @DisplayName("デモ用の変更は、通常の変更から使い手の作成と権限だけを除いたもの。表と索引を作る文は、1 つも減らない")
  void removesOnlyRoleStatements() throws Exception {
    var normal = Path.of("src/main/resources/db/migration");
    try (var files = Files.list(normal)) {
      for (var file : files.toList()) {
        var original = Files.readString(file);
        var demo = Files.readString(DEMO_MIGRATION.resolve(file.getFileName()));
        assertThat(demo).doesNotContain("CREATE ROLE", "pg_read_all_data");
        assertThat(demo).doesNotContainPattern("(?m)^GRANT .* TO bouquet_app;");
        for (var statement :
            List.of("CREATE TABLE", "CREATE INDEX", "CREATE SEQUENCE", "INSERT INTO")) {
          assertThat(countOf(demo, statement))
              .as(file.getFileName() + " の " + statement)
              .isEqualTo(countOf(original, statement));
        }
      }
    }
  }

  private static long countOf(String text, String part) {
    return text.lines().filter(line -> line.stripLeading().startsWith(part)).count();
  }

  private static void assertThatSchemaIsComplete(DriverManagerDataSource source) {
    List<String> tables =
        JdbcClient.create(source)
            .sql("SELECT tablename FROM pg_tables WHERE schemaname = 'public' ORDER BY 1")
            .query(String.class)
            .list();
    assertThat(tables)
        .contains(
            "item",
            "product",
            "stock_lot",
            "planned_arrival",
            "purchase_order",
            "customer",
            "shop_order",
            "order_delivery_change",
            "service_state",
            "flyway_schema_history");
  }
}
