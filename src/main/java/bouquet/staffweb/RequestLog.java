package bouquet.staffweb;

import bouquet.accounts.Accounts;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;
import org.slf4j.spi.LoggingEventBuilder;
import org.springframework.stereotype.Component;

/** 要求が終わったときの 1 行（NFR10.1、NFR10.6）。入力の値と問い合わせの文字は残さない。 */
@Component
class RequestLog {
  private static final Logger LOG = LoggerFactory.getLogger(RequestLog.class);
  private static final Duration SLOW = Duration.ofSeconds(2);

  private final Routes routes;

  RequestLog(Routes routes) {
    this.routes = routes;
  }

  void write(HttpServletRequest request, HttpServletResponse response, Duration time) {
    var failure = RequestFacts.failureOf(request);
    var isFailed = failure != null || response.getStatus() == 500;
    if (isFailed) {
      describe(LOG.atError(), "request.failed", request, response, time)
          .setCause(failure)
          .log("要求を処理できませんでした。");
      return;
    }
    if (isHealthCheck(request)) {
      // 失敗したときは、確かめる部品が残す。
      return;
    }
    var isSlow = time.compareTo(SLOW) > 0;
    // 管理者だけの入口を使おうとした試みは、数えて気付けるように警告とする（NFR10.9）。
    var isWarning = isSlow || Accounts.ADMIN_ONLY.equals(RequestFacts.refusalOf(request));
    describe(
            LOG.atLevel(isWarning ? Level.WARN : Level.INFO),
            "request.completed",
            request,
            response,
            time)
        .log(isSlow ? "要求に時間がかかりました。" : "要求が終わりました。");
  }

  private LoggingEventBuilder describe(
      LoggingEventBuilder line,
      String event,
      HttpServletRequest request,
      HttpServletResponse response,
      Duration time) {
    var described =
        line.addKeyValue("event", event)
            .addKeyValue("method", methodOf(request))
            .addKeyValue("route", routes.nameOf(request.getRequestURI()))
            .addKeyValue("status", response.getStatus())
            .addKeyValue("durationMillis", time.toMillis());
    var identity = RequestFacts.identityOf(request);
    if (identity != null) {
      described = described.addKeyValue("staffId", identity.actor().id());
    }
    var refusal = RequestFacts.refusalOf(request);
    return refusal == null ? described : described.addKeyValue("refusal", refusal);
  }

  /** 送る側が決められる文字を、そのまま残さない。 */
  private static String methodOf(HttpServletRequest request) {
    return switch (request.getMethod()) {
      case "GET", "HEAD", "POST", "PUT", "PATCH", "DELETE", "OPTIONS" -> request.getMethod();
      default -> "(その他)";
    };
  }

  private static boolean isHealthCheck(HttpServletRequest request) {
    var path = request.getRequestURI();
    return path.equals(StaffGateFilter.LIVE) || path.equals(StaffGateFilter.READY);
  }
}
