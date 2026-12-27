package bouquet.web;

import bouquet.shared.Refusal;
import bouquet.shared.logging.OperationNumber;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.apache.tomcat.util.http.InvalidParameterException;
import org.slf4j.MDC;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.DisconnectedClientHelper;

/**
 * すべての要求が初めに通る所。
 *
 * <p>守りのヘッダーを付け、宛先の名前と大きさを確かめ、問い合わせ番号を決める。後の部品の仕組みの失敗は、ここ 1 か所で受け止める。終わったら、要求の記録を 1 行残す。
 * 入口ごとの違い（社内と得意先）は、{@link Area} の実装から受ける。
 */
public class EntryFilter extends OncePerRequestFilter {
  private static final Set<String> HOSTS = Set.of("localhost", "127.0.0.1");

  private final RequestLog requestLog;
  private final List<Area> areas;
  private final List<String> hostSuffixes;

  public EntryFilter(RequestLog requestLog, List<Area> areas) {
    this(requestLog, areas, List.of());
  }

  /** hostSuffixes は、localhost のほかに受ける宛先の末尾（デモ環境だけが設定する。例: .herokuapp.com）。 */
  public EntryFilter(RequestLog requestLog, List<Area> areas, List<String> hostSuffixes) {
    this.requestLog = requestLog;
    this.areas = areas;
    this.hostSuffixes = hostSuffixes;
  }

  boolean isKnownHost(String name) {
    return HOSTS.contains(name) || hostSuffixes.stream().anyMatch(name::endsWith);
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    var started = System.nanoTime();
    MDC.put(OperationNumber.KEY, RequestFacts.begin(request));
    try {
      SecurityHeaders.add(request, response);
      var area = areaOf(request);
      var refused =
          isKnownHost(request.getServerName())
              ? area.checkRequest(request)
              : CommonFailure.WRONG_HOST;
      if (refused != null) {
        area.send(refused, request, response);
      } else if (isMultipart(request) && !area.hasSessionCookie(request)) {
        // 合言葉を確かめるには本体を読む。ログインしていない人の大きな本体は、読む前に断る。
        RequestFacts.refuse(request, Refusal.NOT_LOGGED_IN);
        area.requireLogin(request, response);
      } else {
        proceed(area, request, response, chain);
      }
    } finally {
      requestLog.write(request, response, Duration.ofNanos(System.nanoTime() - started));
      MDC.remove(OperationNumber.KEY);
    }
  }

  private Area areaOf(HttpServletRequest request) {
    var path = request.getRequestURI();
    return areas.stream().filter(area -> area.covers(path)).findFirst().orElseGet(areas::getFirst);
  }

  /** ファイルを含む形（multipart）の本体か。 */
  public static boolean isMultipart(HttpServletRequest request) {
    var type = request.getContentType();
    return type != null && type.toLowerCase(Locale.ROOT).startsWith("multipart/");
  }

  private static void proceed(
      Area area, HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws IOException {
    try {
      chain.doFilter(request, response);
    } catch (ServletException | IOException | RuntimeException e) {
      var cause = e instanceof ServletException && e.getCause() != null ? e.getCause() : e;
      if (cause instanceof FailureSignal known) {
        area.send(known.kind(), request, response);
        return;
      }
      if (cause instanceof InvalidParameterException invalid) {
        var isTooLarge = invalid.getErrorCode() == HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE;
        area.send(
            isTooLarge ? area.tooLarge(request) : CommonFailure.UNREADABLE, request, response);
        return;
      }
      if (DisconnectedClientHelper.isClientDisconnectedException(cause)) {
        // 見る人が途中で画面を閉じた。答える相手がなく、仕組みの失敗でもない。
        RequestFacts.refuse(request, "client-disconnected");
        return;
      }
      RequestFacts.fail(request, cause);
      if (!response.isCommitted()) {
        area.send(
            CommonFailure.ofSystem(request), request, response, SystemFailure.statusOf(cause));
      }
    }
  }
}
