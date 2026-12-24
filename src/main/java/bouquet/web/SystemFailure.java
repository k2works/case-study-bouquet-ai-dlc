package bouquet.web;

import bouquet.shared.database.BusyException;
import java.sql.SQLException;
import org.springframework.transaction.CannotCreateTransactionException;

/** 仕組みの失敗の見分け方。 */
public final class SystemFailure {
  private SystemFailure() {}

  /** 保存場所が使えないか、混んでいるだけなら 503。ほかは 500。 */
  public static int statusOf(Throwable failure) {
    for (var cause = failure; cause != null; cause = cause.getCause()) {
      if (cause instanceof BusyException
          || cause instanceof CannotCreateTransactionException
          || (cause instanceof SQLException sql && isUnavailable(sql.getSQLState()))) {
        return 503;
      }
    }
    return 500;
  }

  /** SQLSTATE の 08（つなぎ）、53（資源の不足）、57（止める合図、打ち切り）、55P03（行を待つ時間切れ）。 */
  private static boolean isUnavailable(String state) {
    return state == null
        || state.startsWith("08")
        || state.startsWith("53")
        || state.startsWith("57")
        || state.equals("55P03");
  }
}
