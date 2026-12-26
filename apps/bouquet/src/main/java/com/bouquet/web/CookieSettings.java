package com.bouquet.web;

import com.bouquet.shared.SetupException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.ResponseCookie.ResponseCookieBuilder;
import org.springframework.stereotype.Component;

/** Cookie に共通の設定です（NFR4.5）。期限は付けず、ブラウザーを閉じると消えます。 */
@Component
class CookieSettings {

  private final boolean secure;

  CookieSettings(Environment environment, @Value("${bouquet.cookies.secure}") boolean secure) {
    if (!secure && !environment.acceptsProfiles(Profiles.of("dev", "test"))) {
      throw new SetupException("bouquet.cookies.secure を false にできるのは、開発用（dev）かテスト用（test）の設定だけです。");
    }
    this.secure = secure;
  }

  boolean secure() {
    return secure;
  }

  void applyTo(ResponseCookieBuilder cookie) {
    cookie.httpOnly(true).secure(secure).sameSite("Lax").path("/");
  }
}
