package com.example.bouquet.staffui;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.XorCsrfTokenRequestAttributeHandler;
import org.springframework.stereotype.Component;
import org.springframework.web.util.WebUtils;

/** ログイン中の印のクッキーを渡し、読み、消す（SD3）。 */
@Component
public class StaffCookies {

  private static final String NAME = "bouquet-staff";

  private final CsrfTokenRepository csrfTokens;
  private final XorCsrfTokenRequestAttributeHandler screenTokens =
      new XorCsrfTokenRequestAttributeHandler();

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

  /** 印を消す。印が届いた要求にだけ使う（BR34.10）。 */
  public void end(HttpServletRequest request, HttpServletResponse response) {
    response.addHeader(HttpHeaders.SET_COOKIE, cookie("").maxAge(0).build().toString());
    renewCsrf(request, response);
  }

  /** 操作の確かめの値を新しくする。同じ答えで画面を書き出すとき（S1 の片付け）にも合うよう、画面に渡す値も新しくする。 */
  private void renewCsrf(HttpServletRequest request, HttpServletResponse response) {
    CsrfToken token = csrfTokens.generateToken(request);
    csrfTokens.saveToken(token, request, response);
    screenTokens.handle(request, response, () -> token);
  }

  /** PC の中だけで使い、通信を暗号化しないので、Secure は付けない。外に公開する版では必ず付ける。 */
  private static ResponseCookie.ResponseCookieBuilder cookie(String value) {
    return ResponseCookie.from(NAME, value).httpOnly(true).sameSite("Strict").path("/");
  }
}
