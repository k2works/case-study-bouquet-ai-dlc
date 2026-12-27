package bouquet.privacy.backup;

import bouquet.shared.database.DatabaseSettings;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Optional;
import java.util.Properties;

/**
 * 1 日 1 回の処理、控えの作成、起動のときの続き、手元の命令が、同じ鍵で使う勧告ロック（NFR7.48）。
 *
 * <p>枠の外の直接の接続 1 本（bouquet-daily-lock）で取る。接続が切れれば保存場所が自動で外すため、ロックが残らない。
 */
public final class AdvisoryLock implements LockProof, AutoCloseable {
  /** 鍵。固定の 64 ビットの値。 */
  public static final long KEY = 0x626F757175657401L;

  private final Connection connection;

  private AdvisoryLock(Connection connection) {
    this.connection = connection;
  }

  /** 取れれば返す。ほかが持っているとき、つなげないときは空。 */
  public static Optional<AdvisoryLock> tryAcquire(DatabaseSettings settings) {
    var properties = new Properties();
    properties.setProperty("user", settings.username());
    properties.setProperty("password", settings.password());
    properties.setProperty("connectTimeout", "5");
    properties.setProperty("ApplicationName", "bouquet-daily-lock");
    properties.setProperty("logServerErrorDetail", "false");
    Connection connection;
    try {
      connection = DriverManager.getConnection(settings.url(), properties);
    } catch (SQLException e) {
      return Optional.empty();
    }
    try (var statement = connection.prepareStatement("SELECT pg_try_advisory_lock(?)")) {
      statement.setLong(1, KEY);
      try (var result = statement.executeQuery()) {
        if (result.next() && result.getBoolean(1)) {
          return Optional.of(new AdvisoryLock(connection));
        }
      }
    } catch (SQLException e) {
      // 取れなかったものとして扱う。
    }
    closeQuietly(connection);
    return Optional.empty();
  }

  /** ロックの接続が生きているか。段の間に確かめる。 */
  @Override
  public boolean isHeld() {
    try {
      return !connection.isClosed() && connection.isValid(2);
    } catch (SQLException e) {
      return false;
    }
  }

  @Override
  public void close() {
    try {
      if (!connection.isClosed()) {
        try (var statement = connection.prepareStatement("SELECT pg_advisory_unlock(?)")) {
          statement.setLong(1, KEY);
          statement.execute();
        }
      }
    } catch (SQLException e) {
      // 接続を閉じれば外れる。
    }
    closeQuietly(connection);
  }

  private static void closeQuietly(Connection connection) {
    try {
      connection.close();
    } catch (SQLException e) {
      // 閉じられなくても、続ける。
    }
  }
}
