package com.example.bouquet.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.zaxxer.hikari.HikariDataSource;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@Tag("u3")
@DisplayName("保存先が行を待つ時間")
class FractionalLockWaitTest {

  /** H2 が、行を待ちきれなかったときに返す番号。 */
  private static final int LOCK_TIMEOUT = 50200;

  @TempDir Path varDir;

  @Test
  @DisplayName("SELECT … FOR UPDATE WAIT 0.5 の小数の秒を受け付け、0.5 秒前後で待ちきれない誤りを返す（RD23）")
  void acceptsFractionalSeconds() throws SQLException {
    try (HikariDataSource dataSource = DatabaseFile.dataSource(varDir);
        Connection first = dataSource.getConnection();
        Connection second = dataSource.getConnection()) {
      try (Statement create = first.createStatement()) {
        create.execute("CREATE TABLE probe (id INT PRIMARY KEY)");
        create.execute("INSERT INTO probe VALUES (1)");
      }
      first.setAutoCommit(false);
      second.setAutoCommit(false);
      try (Statement holder = first.createStatement()) {
        holder.executeQuery("SELECT id FROM probe WHERE id = 1 FOR UPDATE").close();

        long started = System.nanoTime();
        SQLException timeout =
            catchThrowableOfType(
                SQLException.class,
                () -> {
                  try (Statement waiter = second.createStatement()) {
                    waiter.executeQuery("SELECT id FROM probe WHERE id = 1 FOR UPDATE WAIT 0.5");
                  }
                });
        Duration waited = Duration.ofNanos(System.nanoTime() - started);

        assertThat(timeout.getErrorCode()).isEqualTo(LOCK_TIMEOUT);
        assertThat(waited).isBetween(Duration.ofMillis(350), Duration.ofMillis(1_500));
      }
      first.rollback();
      second.rollback();
    }
  }
}
