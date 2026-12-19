package bouquet.shared.logging;

import bouquet.shared.StartupException;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxy;
import java.sql.SQLException;
import org.jspecify.annotations.Nullable;
import org.postgresql.util.PSQLException;

/**
 * 記録に残してよい、エラーの手がかり（NFR10.1）。
 *
 * <p>例外の文には入力の値が混ざることがあるため、種類、コードの場所、保存場所の番号と決まりの名前だけを取り出す。
 *
 * @param type 受け止めた例外の種類
 * @param cause 一番元の例外の種類。ほかの例外が元でなければ null
 * @param location この仕組みのコードのうち、一番深い場所
 * @param sqlState 保存場所の番号（SQLSTATE）
 * @param constraint 保存場所の、合わなかった決まりの名前
 * @param reason 起動をやめた理由。この仕組みが決めた文だけで、入力の値を含まない
 */
record ErrorSummary(
    String type,
    @Nullable String cause,
    @Nullable String location,
    @Nullable String sqlState,
    @Nullable String constraint,
    @Nullable String reason) {

  /** 例外の付いた出来事から取り出す。付いていなければ null。 */
  static @Nullable ErrorSummary of(ILoggingEvent event) {
    return event.getThrowableProxy() instanceof ThrowableProxy proxy
        ? of(proxy.getThrowable())
        : null;
  }

  private static ErrorSummary of(Throwable error) {
    var root = error;
    String location = null;
    String sqlState = null;
    String constraint = null;
    for (var cause = error; cause != null; cause = cause.getCause()) {
      root = cause;
      var place = locationOf(cause);
      location = place == null ? location : place;
      if (cause instanceof SQLException failure && failure.getSQLState() != null) {
        sqlState = failure.getSQLState();
      }
      if (cause instanceof PSQLException failure && failure.getServerErrorMessage() != null) {
        constraint = failure.getServerErrorMessage().getConstraint();
      }
    }
    return new ErrorSummary(
        error.getClass().getName(),
        error.getCause() == null ? null : root.getClass().getName(),
        location,
        sqlState,
        constraint,
        StartupException.messageIn(error).orElse(null));
  }

  private static @Nullable String locationOf(Throwable error) {
    for (var frame : error.getStackTrace()) {
      if (frame.getClassName().startsWith("bouquet.")) {
        return frame.toString();
      }
    }
    return error.getStackTrace().length == 0 ? null : error.getStackTrace()[0].toString();
  }

  /** 人が読む形。 */
  @Override
  public String toString() {
    var text = new StringBuilder(type);
    append(text, "元", cause);
    append(text, "場所", location);
    append(text, "SQLSTATE", sqlState);
    append(text, "決まり", constraint);
    append(text, "理由", reason);
    return text.toString();
  }

  private static void append(StringBuilder text, String name, @Nullable String value) {
    if (value != null) {
      text.append(", ").append(name).append('=').append(value);
    }
  }
}
