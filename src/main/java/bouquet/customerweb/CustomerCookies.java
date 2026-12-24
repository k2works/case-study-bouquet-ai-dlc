package bouquet.customerweb;

import bouquet.shared.Secret;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.stereotype.Component;
import org.springframework.web.util.WebUtils;

/** 得意先のログインの値と合言葉の Cookie（NFR3.3、NFR5.2）。社内の Cookie とは名前も場所（/shop）も分ける。 */
@Component
class CustomerCookies {
  static final String SESSION = "bouquet_pure_customer";
  static final String CSRF = "bouquet_pure_customer_csrf";

  private final boolean isSecure;
  private final CookieCsrfTokenRepository csrfTokens = new CookieCsrfTokenRepository();

  CustomerCookies(@Value("${bouquet.web.secure-cookies}") boolean isSecure) {
    this.isSecure = isSecure;
    csrfTokens.setCookieName(CSRF);
    csrfTokens.setCookiePath(CustomerPaths.ROOT);
    csrfTokens.setCookieCustomizer(cookie -> cookie.sameSite("Lax").secure(isSecure));
  }

  CsrfTokenRepository csrfTokens() {
    return csrfTokens;
  }

  Optional<Secret> readSession(HttpServletRequest request) {
    var cookie = WebUtils.getCookie(request, SESSION);
    return cookie == null || cookie.getValue().isEmpty()
        ? Optional.empty()
        : Optional.of(new Secret(cookie.getValue()));
  }

  /** 新しいログインの値を渡す。合言葉も新しくする。 */
  void startSession(HttpServletRequest request, HttpServletResponse response, Secret token) {
    response.addHeader(HttpHeaders.SET_COOKIE, sessionCookie(token.reveal()).build().toString());
    csrfTokens.saveToken(null, request, response);
  }

  /** ログインの値を消す。合言葉も新しくする。 */
  void endSession(HttpServletRequest request, HttpServletResponse response) {
    response.addHeader(HttpHeaders.SET_COOKIE, sessionCookie("").maxAge(0).build().toString());
    csrfTokens.saveToken(null, request, response);
  }

  private ResponseCookie.ResponseCookieBuilder sessionCookie(String value) {
    return ResponseCookie.from(SESSION, value)
        .path(CustomerPaths.ROOT)
        .httpOnly(true)
        .sameSite("Lax")
        .secure(isSecure);
  }
}
