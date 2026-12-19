package bouquet.staffweb;

import bouquet.shared.logging.OperationNumber;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.Set;
import org.apache.tomcat.util.http.InvalidParameterException;
import org.slf4j.MDC;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.DisconnectedClientHelper;

/**
 * すべての要求が初めに通る所。
 *
 * <p>守りのヘッダーを付け、宛先の名前と大きさを確かめ、問い合わせ番号を決める。後の部品の仕組みの失敗は、ここ 1 か所で受け止める。終わったら、要求の記録を 1 行残す。
 */
class EntryFilter extends OncePerRequestFilter {
  private static final Set<String> HOSTS = Set.of("localhost", "127.0.0.1");
  private static final long MAX_BYTES = 1024 * 1024;
  private static final String CONTENT_SECURITY_POLICY =
      "default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self';"
          + " object-src 'none'; base-uri 'none'; form-action 'self'; frame-ancestors 'none'";

  private final RequestLog requestLog;

  EntryFilter(RequestLog requestLog) {
    this.requestLog = requestLog;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    var started = System.nanoTime();
    MDC.put(OperationNumber.KEY, RequestFacts.begin(request));
    try {
      addHeaders(request, response);
      if (!HOSTS.contains(request.getServerName())) {
        Failure.WRONG_HOST.send(request, response);
      } else if (request.getContentLengthLong() > MAX_BYTES) {
        Failure.TOO_LARGE.send(request, response);
      } else {
        proceed(request, response, chain);
      }
    } finally {
      requestLog.write(request, response, Duration.ofNanos(System.nanoTime() - started));
      MDC.remove(OperationNumber.KEY);
    }
  }

  private static void addHeaders(HttpServletRequest request, HttpServletResponse response) {
    response.setHeader("Content-Security-Policy", CONTENT_SECURITY_POLICY);
    response.setHeader("X-Content-Type-Options", "nosniff");
    response.setHeader("Referrer-Policy", "same-origin");
    if (!request.getRequestURI().startsWith(StaffGateFilter.ASSETS)) {
      response.setHeader("Cache-Control", "no-store");
    }
  }

  private static void proceed(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws IOException {
    try {
      chain.doFilter(request, response);
    } catch (ServletException | IOException | RuntimeException e) {
      var cause = e instanceof ServletException && e.getCause() != null ? e.getCause() : e;
      if (cause instanceof FailureException known) {
        known.failure().send(request, response);
        return;
      }
      if (cause instanceof InvalidParameterException invalid) {
        var isTooLarge = invalid.getErrorCode() == HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE;
        (isTooLarge ? Failure.TOO_LARGE : Failure.UNREADABLE).send(request, response);
        return;
      }
      if (DisconnectedClientHelper.isClientDisconnectedException(cause)) {
        // 見る人が途中で画面を閉じた。答える相手がなく、仕組みの失敗でもない。
        RequestFacts.refuse(request, "client-disconnected");
        return;
      }
      RequestFacts.fail(request, cause);
      if (!response.isCommitted()) {
        Failure.ofSystem(request).send(request, response, SystemFailure.statusOf(cause));
      }
    }
  }
}
