package com.bouquet.web;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseCookie.ResponseCookieBuilder;
import org.springframework.stereotype.Component;
import org.springframework.web.util.WebUtils;

/**
 * 移った先の画面に、一度だけ出す知らせです（NFR8.68）。
 *
 * <p>この仕組みはログインの状態を HTTP のセッションに持たないので、Spring MVC のフラッシュ属性（セッションに入る）は使わず、短い Cookie
 * で渡します。入れるのは、知らせの種類と注文番号だけで、個人情報は入れません。 読むと消えます。
 */
@Component
public class OneTimeNotice {

  private static final String COOKIE_NAME = "BOUQUET_NOTICE";
  private static final int SECONDS = 60;

  private final CookieSettings cookieSettings;

  OneTimeNotice(CookieSettings cookieSettings) {
    this.cookieSettings = cookieSettings;
  }

  /**
   * 次に開く画面のための知らせを置きます。
   *
   * @param scope Cookie を送る範囲のアドレス
   * @param value 知らせの種類と対象。ここに個人情報は入れない
   */
  public void put(HttpServletResponse response, String scope, String value) {
    ResponseCookieBuilder cookie = ResponseCookie.from(COOKIE_NAME, value).maxAge(SECONDS);
    send(response, scope, cookie);
  }

  /** 置いた値が同じなら、知らせを消して true を返します。違う値や、置いていないときは、何も変えず false を返します。 */
  public boolean take(
      HttpServletRequest request, HttpServletResponse response, String scope, String value) {
    Cookie cookie = WebUtils.getCookie(request, COOKIE_NAME);
    if (cookie == null || !value.equals(cookie.getValue())) {
      return false;
    }
    send(response, scope, ResponseCookie.from(COOKIE_NAME, "").maxAge(0));
    return true;
  }

  private void send(HttpServletResponse response, String scope, ResponseCookieBuilder cookie) {
    cookieSettings.applyTo(cookie);
    cookie.path(scope);
    response.addHeader(HttpHeaders.SET_COOKIE, cookie.build().toString());
  }
}
