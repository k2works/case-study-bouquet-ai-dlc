package com.bouquet.testing;

import com.zaxxer.hikari.HikariDataSource;
import java.sql.SQLException;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** 本物の PostgreSQL につないで、アプリ全体を動かすテストの土台です。テストのたびに、表を空にし、時計を戻します。 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import({QueryCounter.class, TestClock.class, TestAccounts.class, TestShop.class})
public abstract class DatabaseTest {

  /** テストの実行の間、1 つの入れ物を使い回します。終わると Testcontainers が消します。 */
  private static final PostgreSQLContainer POSTGRES = TestPostgres.create();

  static {
    POSTGRES.start();
  }

  @Autowired protected JdbcTemplate jdbc;
  @Autowired protected QueryCounter queryCounter;
  @Autowired protected TestClock testClock;
  @LocalServerPort protected int port;

  @DynamicPropertySource
  static void databaseSettings(DynamicPropertyRegistry registry) {
    TestPostgres.settingsFor(POSTGRES).forEach((name, value) -> registry.add(name, () -> value));
  }

  @BeforeEach
  void 表を空にして時計を戻す() {
    List<String> tables =
        jdbc.queryForList(
            """
            select format('%I.%I', table_schema, table_name) from information_schema.tables
            where table_schema in ('accounts', 'catalog', 'ordering', 'inventory')
            """,
            String.class);
    jdbc.execute("truncate " + String.join(", ", tables) + " restart identity cascade");
    jdbc.execute("alter sequence ordering.order_number_seq restart");
    testClock.set(TestClock.DEFAULT_NOW);
  }

  /** 表の行の数です。 */
  protected int countOf(String table) {
    return jdbc.queryForObject("select count(*) from " + table, Integer.class);
  }

  /** アプリが今使っている、データベースの接続の数です。 */
  protected int connectionsInUse() {
    try {
      return jdbc.getDataSource()
          .unwrap(HikariDataSource.class)
          .getHikariPoolMXBean()
          .getActiveConnections();
    } catch (SQLException e) {
      throw new IllegalStateException(e);
    }
  }
}
