package bouquet.shared.database;

import bouquet.shared.StartupException;
import java.sql.SQLException;
import java.time.Duration;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 起動のときに、保存場所につながるまで待つ。 */
final class DatabaseStartup {
  private static final Logger LOG = LoggerFactory.getLogger(DatabaseStartup.class);
  private static final Duration INTERVAL = Duration.ofMillis(500);

  /** 使い手の名前かパスワードが違うことを示す、保存場所の番号の初めの 2 文字。 */
  private static final String AUTHENTICATION_FAILED = "28";

  private DatabaseStartup() {}

  static void waitUntilReady(DataSource dataSource, Duration limit) {
    var deadline = System.nanoTime() + limit.toNanos();
    while (true) {
      try (var connection = dataSource.getConnection()) {
        if (connection.isValid(2)) {
          return;
        }
      } catch (SQLException e) {
        rejectWrongPassword(e);
        LOG.info("保存場所につながるのを待っています。");
      }
      if (System.nanoTime() >= deadline) {
        throw new StartupException(
            "保存場所に %d秒以内につながりませんでした。保存場所が動いているかを確かめてください。".formatted(limit.toSeconds()));
      }
      pause();
    }
  }

  private static void rejectWrongPassword(SQLException failure) {
    for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
      if (cause instanceof SQLException e
          && e.getSQLState() != null
          && e.getSQLState().startsWith(AUTHENTICATION_FAILED)) {
        throw new StartupException("保存場所に入れませんでした。.env のパスワードが、保存場所を作ったときのものかを確かめてください。", e);
      }
    }
  }

  private static void pause() {
    try {
      Thread.sleep(INTERVAL);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new StartupException("保存場所を待つ途中で止められました。", e);
    }
  }
}
