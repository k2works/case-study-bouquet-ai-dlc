package com.bouquet.testing;

import com.zaxxer.hikari.HikariDataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** 別の接続で命令を動かし、保存する直前で止めます。閉じると、保存せずに取り消します。 */
public final class HeldChange implements AutoCloseable {

  private static final long LIMIT_NANOS = Duration.ofSeconds(10).toNanos();

  private final JdbcTemplate observer;
  private final Connection connection;

  public HeldChange(JdbcTemplate jdbc, String... statements) throws SQLException {
    HikariDataSource pool = jdbc.getDataSource().unwrap(HikariDataSource.class);
    DriverManagerDataSource separate =
        new DriverManagerDataSource(pool.getJdbcUrl(), pool.getUsername(), pool.getPassword());
    observer = new JdbcTemplate(separate);
    connection = separate.getConnection();
    connection.setAutoCommit(false);
    try (Statement statement = connection.createStatement()) {
      for (String sql : statements) {
        statement.execute(sql);
      }
    }
  }

  /** ほかの操作が、決まった数だけデータベースで待っていることを確かめます。 */
  public void awaitWaiting(int count) {
    long startedAt = System.nanoTime();
    while (waiting() < count) {
      if (System.nanoTime() - startedAt > LIMIT_NANOS) {
        throw new IllegalStateException("待っている操作が " + count + " 件になりませんでした");
      }
      Thread.onSpinWait();
    }
  }

  public void commit() throws SQLException {
    connection.commit();
  }

  @Override
  public void close() throws SQLException {
    connection.rollback();
    connection.close();
  }

  private int waiting() {
    return observer.queryForObject(
        """
        select count(*) from pg_stat_activity
        where datname = current_database() and wait_event_type = 'Lock'
        """,
        Integer.class);
  }
}
