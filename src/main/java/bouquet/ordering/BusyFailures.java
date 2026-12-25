package bouquet.ordering;

import bouquet.shared.database.BusyException;
import java.sql.SQLException;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.CannotGetJdbcConnectionException;
import org.springframework.transaction.CannotCreateTransactionException;

/**
 * 待ちきれなかった失敗（lock-timeout）の原因の分け方。注文の確定（U5）と、届け日の変更と取り消し（U6）が同じ表を使う。
 *
 * <p>原因は、門（gate）、押さえ（lock）、行き詰まり（deadlock）、つなぎ（connection）のどれか。
 */
final class BusyFailures {
  /** 待ちきれなかった理由（取り決めの名前）。 */
  static final String LOCK_TIMEOUT = "lock-timeout";

  private BusyFailures() {}

  /** 失敗の原因。待ちきれなかった失敗でなければ null（呼んだ側が、そのまま例外として伝える）。 */
  static @Nullable String causeOf(Throwable failure) {
    for (var cause = failure; cause != null; cause = cause.getCause()) {
      if (cause instanceof BusyException) {
        return "gate";
      }
      if (cause instanceof CannotCreateTransactionException
          || cause instanceof CannotGetJdbcConnectionException) {
        return "connection";
      }
      if (cause instanceof SQLException sql && sql.getSQLState() != null) {
        var state = sql.getSQLState();
        if (state.equals("55P03")) {
          return "lock";
        }
        if (state.equals("40P01")) {
          return "deadlock";
        }
        if (state.startsWith("08")) {
          return "connection";
        }
      }
    }
    return null;
  }
}
