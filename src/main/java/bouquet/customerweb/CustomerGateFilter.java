package bouquet.customerweb;

import bouquet.accounts.CustomerAccounts;
import bouquet.accounts.CustomerIdentity;
import bouquet.accounts.SessionExpiry;
import bouquet.shared.Refusal;
import bouquet.shared.Result;
import bouquet.shared.Secret;
import bouquet.web.ActorLabel;
import bouquet.web.RequestFacts;
import bouquet.web.SafeReturn;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 得意先のログインの関門（NFR3.1）。許す入口だけを並べ、ほかは全部ログインを求める。
 *
 * <p>仮のパスワードで入った直後は、新しいパスワードを決めることとログアウトだけができる（BR29.7）。
 */
class CustomerGateFilter extends OncePerRequestFilter {
  /** 確かめた得意先（CustomerIdentity）。 */
  static final String IDENTITY = "bouquet.customerIdentity";

  /** 残り時間（Duration）。REMAINING の要求にだけある。 */
  static final String REMAINING_TIME = "bouquet.customerRemainingTime";

  private static final Set<String> OPEN = Set.of(CustomerPaths.LOGIN, CustomerPaths.REGISTER);
  private static final Set<String> BEFORE_PASSWORD =
      Set.of(CustomerPaths.PASSWORD, CustomerPaths.LOGOUT, CustomerPaths.EXTEND);
  private static final Set<String> FROM_SCRIPT =
      Set.of(CustomerPaths.REMAINING, CustomerPaths.EXTEND);

  private final CustomerAccounts accounts;
  private final CustomerCookies cookies;
  private final SafeReturn safeReturn;

  CustomerGateFilter(CustomerAccounts accounts, CustomerCookies cookies, SafeReturn safeReturn) {
    this.accounts = accounts;
    this.cookies = cookies;
    this.safeReturn = safeReturn;
  }

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    return OPEN.contains(request.getServletPath());
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    var token = cookies.readSession(request).orElse(null);
    if (request.getServletPath().equals(CustomerPaths.REMAINING)) {
      // 操作と数えないため、期限を延ばす確かめを呼ばない。
      var remaining = token == null ? null : accounts.remainingTime(token).orElse(null);
      if (remaining == null) {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        return;
      }
      request.setAttribute(REMAINING_TIME, remaining);
      chain.doFilter(request, response);
      return;
    }
    var identified = identify(token);
    if (!identified.isDone()) {
      refuse(request, response, identified.refusal());
      return;
    }
    var identity = identified.value();
    request.setAttribute(IDENTITY, identity);
    request.setAttribute(RequestFacts.ACTOR, new ActorLabel("customerId", identity.actor().id()));
    if (identity.mustChangePassword() && !BEFORE_PASSWORD.contains(request.getServletPath())) {
      RequestFacts.refuse(request, "must-change-password");
      redirect(response, safeReturn.append(CustomerPaths.PASSWORD, nextOf(request)));
      return;
    }
    chain.doFilter(request, response);
  }

  private Result<CustomerIdentity> identify(@Nullable Secret token) {
    return token == null ? Result.refused(Refusal.NOT_LOGGED_IN) : accounts.identifyCustomer(token);
  }

  private void refuse(HttpServletRequest request, HttpServletResponse response, Refusal refusal) {
    RequestFacts.refuse(request, refusal.reason());
    cookies.endSession(request, response);
    var reason =
        refusal.details() == SessionExpiry.TEMPORARY_PASSWORD
            ? CustomerAccounts.TEMPORARY_EXPIRED
            : refusal.reason();
    sendToLogin(
        request,
        response,
        safeReturn.append(CustomerPaths.LOGIN + "?reason=" + reason, nextOf(request)));
  }

  /** ログインの値がない要求に、ログインを求める。 */
  static void requireLogin(HttpServletRequest request, HttpServletResponse response) {
    sendToLogin(request, response, CustomerPaths.LOGIN + "?reason=" + Refusal.NOT_LOGGED_IN);
  }

  private static void sendToLogin(
      HttpServletRequest request, HttpServletResponse response, String loginPath) {
    if (FROM_SCRIPT.contains(request.getServletPath())) {
      response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
    } else {
      redirect(
          response,
          request.getServletPath().equals(CustomerPaths.LOGOUT) ? CustomerPaths.LOGIN : loginPath);
    }
  }

  /** 見ようとした画面だけを覚える。保存しようとした内容は残さない。 */
  private static @Nullable String nextOf(HttpServletRequest request) {
    return RequestFacts.isReading(request) ? RequestFacts.locationOf(request) : null;
  }

  private static void redirect(HttpServletResponse response, String path) {
    response.setStatus(HttpServletResponse.SC_SEE_OTHER);
    response.setHeader("Location", path);
  }

  /** 使うために Duration を読み込んでおく型の確認（残り時間の型）。 */
  static Duration remainingOf(HttpServletRequest request) {
    return (Duration) request.getAttribute(REMAINING_TIME);
  }
}
