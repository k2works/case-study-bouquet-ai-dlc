package bouquet.staffweb;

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

/** ログインの値と、合言葉の Cookie（NFR3.3、NFR5.2）。 */
@Component
class StaffCookies {
  private static final String SESSION = "bouquet_pure_staff";
  private static final String CSRF = "bouquet_pure_csrf";

  private final boolean isSecure;
  private final CookieCsrfTokenRepository csrfTokens = new CookieCsrfTokenRepository();

  /**
   * @param isSecure 暗号化された通信だけに付ける印。この PC の中だけで使う間は付けない
   */
  StaffCookies(@Value("${bouquet.web.secure-cookies}") boolean isSecure) {
    this.isSecure = isSecure;
    csrfTokens.setCookieName(CSRF);
    csrfTokens.setCookiePath("/");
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
    add(response, sessionCookie(token.reveal()).build());
    csrfTokens.saveToken(null, request, response);
  }

  /** ログインの値を消す。合言葉も新しくする。 */
  void endSession(HttpServletRequest request, HttpServletResponse response) {
    add(response, sessionCookie("").maxAge(0).build());
    csrfTokens.saveToken(null, request, response);
  }

  private ResponseCookie.ResponseCookieBuilder sessionCookie(String value) {
    return ResponseCookie.from(SESSION, value)
        .path("/")
        .httpOnly(true)
        .sameSite("Lax")
        .secure(isSecure);
  }

  private static void add(HttpServletResponse response, ResponseCookie cookie) {
    response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
  }
}
