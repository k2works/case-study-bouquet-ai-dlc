package bouquet.shared.database;

import com.zaxxer.hikari.HikariDataSource;

/** 保存場所へのつなぎ。本数と待つ時間は、infrastructure-specification.md の数による。 */
public final class ConnectionPools {
  private static final int MAIN_CONNECTIONS = 20;
  private static final int COMMAND_CONNECTIONS = 3;
  private static final long CONNECTION_WAIT_MILLIS = 5_000;
  private static final long HEALTH_CONNECTION_WAIT_MILLIS = 1_000;

  private ConnectionPools() {}

  /** すべての画面と命令が使うつなぎ。 */
  public static HikariDataSource main(DatabaseSettings settings) {
    var pool = pool(settings, "main", MAIN_CONNECTIONS, CONNECTION_WAIT_MILLIS);
    pool.setMinimumIdle(2);
    // 保存場所が答えなくなっても、要求を待たせ続けない。問い合わせの上限（10 秒）より長くする。
    pool.addDataSourceProperty("socketTimeout", "15");
    pool.setConnectionInitSql(
        "SET lock_timeout = '5s'; SET statement_timeout = '10s';"
            + " SET idle_in_transaction_session_timeout = '30s'; SET TIME ZONE 'UTC'");
    return pool;
  }

  /** 手元の命令（check-orders、daily、restore-redo など）が使うつなぎ。最小の待機は 0、3 本まで。 */
  public static HikariDataSource command(DatabaseSettings settings) {
    var pool = pool(settings, "command", COMMAND_CONNECTIONS, CONNECTION_WAIT_MILLIS);
    pool.setMinimumIdle(0);
    pool.addDataSourceProperty("socketTimeout", "15");
    pool.setConnectionInitSql(
        "SET lock_timeout = '5s'; SET statement_timeout = '10s';"
            + " SET idle_in_transaction_session_timeout = '30s'; SET TIME ZONE 'UTC'");
    return pool;
  }

  /** 表の変更のためのつなぎ。時間のかかる変更を途中で打ち切らない。 */
  public static HikariDataSource migration(DatabaseSettings settings) {
    // Flyway は、履歴の表、変更、変更の後の処理に、別々のつなぎを同時に使う。
    var pool = pool(settings, "migration", 5, CONNECTION_WAIT_MILLIS);
    pool.setMinimumIdle(0);
    pool.setConnectionInitSql("SET statement_timeout = 0; SET lock_timeout = '5s'");
    return pool;
  }

  /** 動いているかの確かめだけが使う 1 本。ほかの操作が混んでいても確かめられる。 */
  public static HikariDataSource healthCheck(DatabaseSettings settings) {
    var pool = pool(settings, "health", 1, HEALTH_CONNECTION_WAIT_MILLIS);
    pool.setValidationTimeout(500);
    pool.addDataSourceProperty("socketTimeout", "2");
    pool.setConnectionInitSql("SET lock_timeout = '1s'; SET statement_timeout = '1s'");
    return pool;
  }

  private static HikariDataSource pool(
      DatabaseSettings settings, String name, int connections, long waitMillis) {
    var pool = new HikariDataSource();
    pool.setPoolName("bouquet-" + name);
    pool.setJdbcUrl(settings.url());
    pool.setUsername(settings.username());
    pool.setPassword(settings.password());
    pool.setMaximumPoolSize(connections);
    pool.setConnectionTimeout(waitMillis);
    // 起動のときの待ち方は DatabaseStartup が決めるため、ここでは確かめない。
    pool.setInitializationFailTimeout(-1);
    pool.addDataSourceProperty("connectTimeout", "5");
    pool.addDataSourceProperty("ApplicationName", "bouquet-" + name);
    // 保存場所が返す文には入力の値が混ざるため、例外に入れない（NFR4.2）。
    pool.addDataSourceProperty("logServerErrorDetail", "false");
    return pool;
  }
}
