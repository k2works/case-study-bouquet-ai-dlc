package bouquet.staffweb;

import bouquet.accounts.Accounts;
import bouquet.accounts.SessionExpiry;
import bouquet.shared.Refusal;
import bouquet.shared.Result;
import bouquet.shared.Secret;
import bouquet.web.ActorLabel;
import bouquet.web.Paths;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Set;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * ログインの関門（BR3.9、NFR3.1）。
 *
 * <p>許す入口だけを並べ、ほかは全部ログインを求める。書き忘れた入口は拒まれる。
 */
class StaffGateFilter extends OncePerRequestFilter {
  static final String ASSETS = Paths.ASSETS;
  static final String LOGIN = "/login";
  static final String LOGOUT = "/logout";
  static final String PASSWORD = "/password";
  static final String REMAINING = "/session/remaining";
  static final String EXTEND = "/session/extend";
  static final String LIVE = Paths.LIVE;
  static final String READY = Paths.READY;

  /** 担当者の画面と操作。この下のすべての場所を、管理者だけが使える（NFR3.7）。 */
  static final String STAFF_MEMBERS = "/staff-members";

  /** 残り時間（Duration）。REMAINING の要求にだけある。 */
  static final String REMAINING_TIME = "bouquet.remainingTime";

  private static final Set<String> OPEN = Set.of(LOGIN, LIVE, READY);

  /** 仮のパスワードのままで使える入口。 */
  private static final Set<String> BEFORE_PASSWORD = Set.of(PASSWORD, LOGOUT, EXTEND);

  /** 画面の中の小さな処理が呼ぶ入口。ログインの画面へは進めず、番号だけで答える。 */
  private static final Set<String> FROM_SCRIPT = Set.of(REMAINING, EXTEND);

  private final StaffIdentifier identifier;
  private final Accounts accounts;
  private final StaffCookies cookies;
  private final ReturnPath returnPath;

  StaffGateFilter(
      StaffIdentifier identifier, Accounts accounts, StaffCookies cookies, ReturnPath returnPath) {
    this.identifier = identifier;
    this.accounts = accounts;
    this.cookies = cookies;
    this.returnPath = returnPath;
  }

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    var path = request.getServletPath();
    return OPEN.contains(path) || path.startsWith(ASSETS);
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    var token = cookies.readSession(request);
    if (request.getServletPath().equals(REMAINING)) {
      // 操作と数えないため、期限を延ばす確かめを呼ばない（BR3.8）。
      var remaining = token.flatMap(accounts::remainingTime);
      if (remaining.isEmpty()) {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        return;
      }
      request.setAttribute(REMAINING_TIME, remaining.get());
      chain.doFilter(request, response);
      return;
    }
    var identified = identify(token.orElse(null));
    if (!identified.isDone()) {
      refuse(request, response, identified.refusal());
      return;
    }
    var identity = identified.value();
    request.setAttribute(RequestFacts.IDENTITY, identity);
    request.setAttribute(
        bouquet.web.RequestFacts.ACTOR, new ActorLabel("staffId", identity.actor().id()));
    if (identity.mustChangePassword() && !BEFORE_PASSWORD.contains(request.getServletPath())) {
      RequestFacts.refuse(request, "must-change-password");
      redirect(response, withReturnPath(request, PASSWORD));
      return;
    }
    if (isForAdmin(request.getServletPath()) && !identity.actor().isAdmin()) {
      // 業務の部品も、操作ごとに requireAdmin で確かめ直す（BR11.1）。
      RequestFacts.refuse(request, Accounts.ADMIN_ONLY);
      Failure.ADMIN_ONLY.send(request, response);
      return;
    }
    chain.doFilter(request, response);
  }

  private static boolean isForAdmin(String path) {
    return path.equals(STAFF_MEMBERS) || path.startsWith(STAFF_MEMBERS + "/");
  }

  private Result<bouquet.accounts.StaffIdentity> identify(Secret token) {
    return token == null ? Result.refused(Accounts.NOT_LOGGED_IN) : identifier.identify(token);
  }

  private void refuse(HttpServletRequest request, HttpServletResponse response, Refusal refusal)
      throws IOException {
    RequestFacts.refuse(request, refusal.reason());
    if (refusal.reason().equals(Accounts.SERVICE_SUSPENDED)) {
      Failure.SUSPENDED.send(request, response);
      return;
    }
    cookies.endSession(request, response);
    var reason =
        refusal.details() == SessionExpiry.TEMPORARY_PASSWORD
            ? Accounts.TEMPORARY_EXPIRED
            : refusal.reason();
    sendToLogin(request, response, withReturnPath(request, LOGIN + "?reason=" + reason));
  }

  /** ログインの値がない要求に、ログインを求める。 */
  static void requireLogin(HttpServletRequest request, HttpServletResponse response) {
    sendToLogin(request, response, LOGIN + "?reason=" + Accounts.NOT_LOGGED_IN);
  }

  private static void sendToLogin(
      HttpServletRequest request, HttpServletResponse response, String loginPath) {
    if (FROM_SCRIPT.contains(request.getServletPath())) {
      response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
    } else {
      redirect(response, request.getServletPath().equals(LOGOUT) ? LOGIN : loginPath);
    }
  }

  /** 見ようとした画面だけを覚える。保存しようとした内容は残さない。 */
  private String withReturnPath(HttpServletRequest request, String path) {
    return RequestFacts.isReading(request)
        ? returnPath.append(path, RequestFacts.locationOf(request))
        : path;
  }

  private static void redirect(HttpServletResponse response, String path) {
    response.setStatus(HttpServletResponse.SC_SEE_OTHER);
    response.setHeader("Location", path);
  }
}
