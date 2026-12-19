package com.example.bouquet.staffui;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.stereotype.Component;
import org.springframework.web.util.WebUtils;

/** ログイン中の印のクッキーを渡し、読み、消す（SD3）。 */
@Component
public class StaffCookies {

  private static final String NAME = "bouquet-staff";

  private final CsrfTokenRepository csrfTokens;

  /** 操作の確かめの値の置き場所を受け取る。 */
  public StaffCookies(CsrfTokenRepository csrfTokens) {
    this.csrfTokens = csrfTokens;
  }

  /** 届いた印。なければ null。 */
  public String sessionId(HttpServletRequest request) {
    Cookie cookie = WebUtils.getCookie(request, NAME);
    return cookie == null ? null : cookie.getValue();
  }

  /** 新しい印を渡す。ブラウザーを閉じると消える。 */
  void start(String sessionId, HttpServletRequest request, HttpServletResponse response) {
    response.addHeader(HttpHeaders.SET_COOKIE, cookie(sessionId).build().toString());
    renewCsrf(request, response);
  }

  /** 印を消す。 */
  void end(HttpServletRequest request, HttpServletResponse response) {
    response.addHeader(HttpHeaders.SET_COOKIE, cookie("").maxAge(0).build().toString());
    renewCsrf(request, response);
  }

  private void renewCsrf(HttpServletRequest request, HttpServletResponse response) {
    csrfTokens.saveToken(csrfTokens.generateToken(request), request, response);
  }

  /** PC の中だけで使い、通信を暗号化しないので、Secure は付けない。外に公開する版では必ず付ける。 */
  private static ResponseCookie.ResponseCookieBuilder cookie(String value) {
    return ResponseCookie.from(NAME, value).httpOnly(true).sameSite("Strict").path("/");
  }
}
