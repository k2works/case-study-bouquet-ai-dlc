package com.bouquet.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.accounts.screen.Credentials;
import com.bouquet.shared.Role;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.HttpBrowser;
import com.bouquet.testing.HttpBrowser.Page;
import com.bouquet.testing.TestAccounts;
import java.util.Map;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

/** 一覧にないアドレス、CSRF の印、応答の見出し、Cookie を確かめます（NFR4.5、NFR5.3、NFR5.5、NFR5.7、NFR6.4）。 */
@Tag("u1")
class WebSecurityTest extends DatabaseTest {

  private static final String CSRF_COOKIE = "XSRF-TOKEN";
  private static final Map<String, String> HEADERS =
      Map.of(
          "Content-Security-Policy",
          "default-src 'self'; object-src 'none'; base-uri 'none'; form-action 'self';"
              + " frame-ancestors 'none'",
          "X-Content-Type-Options",
          "nosniff",
          "Referrer-Policy",
          "same-origin");

  @Autowired private TestAccounts testAccounts;

  @ParameterizedTest
  @ValueSource(
      strings = {
        "/unknown",
        "/staff",
        "/staff/settings",
        "/orders",
        "/actuator/health",
        "/assets/unknown.css",
        "/staff/%2e%2e/unknown",
        "/login;a=b"
      })
  void 一覧にないアドレスは_ログインしていてもいなくても_404_になる(String path) {
    HttpBrowser staff =
        new HttpBrowser(port).withSession(testAccounts.loggedInStaff(Role.values()));

    for (HttpBrowser browser : new HttpBrowser[] {new HttpBrowser(port), staff}) {
      Page page = browser.get(path);
      assertThat(page.status()).isEqualTo(404);
      assertThat(page.body()).contains("ページが見つかりません").contains("href=\"/\"");
    }
  }

  @Test
  void 一覧にないアドレスへの送信は_CSRF_の印がなくても_404_になる() {
    assertThat(new HttpBrowser(port).postRaw("/unknown", "a=b").status()).isEqualTo(404);
  }

  @Test
  void CSRF_の印がないか違う送信は_403_になり_何も保存しない() {
    HttpBrowser browser =
        new HttpBrowser(port).withSession(testAccounts.loggedInStaff(Role.PURCHASER));
    browser.get("/staff/items/new");
    String item =
        HttpBrowser.form(
            "name",
            "赤バラ",
            "shelfLifeDays",
            "5",
            "purchaseUnit",
            "10",
            "leadTimeDays",
            "2",
            "supplierName",
            "A 生花");

    for (String csrf : new String[] {"", "&_csrf=", "&_csrf=chigau"}) {
      Page page = browser.postRaw("/staff/items", item + csrf);
      assertThat(page.status()).isEqualTo(403);
      assertThat(page.body()).contains("画面を開き直して、もう一度お試しください。");
    }
    assertThat(countOf("catalog.item")).isZero();
  }

  @Test
  void どの応答にも決めた見出しが付き_画面はブラウザーに残さない() {
    HttpBrowser browser = new HttpBrowser(port);

    for (String path : new String[] {"/", "/login", "/unknown", "/login;a=b", "/health"}) {
      Page page = browser.get(path);
      HEADERS.forEach((name, value) ->
          assertThat(page.headers().allValues(name)).as(path + " " + name).containsExactly(value));
      assertThat(page.headers().allValues("Cache-Control")).as(path).containsExactly("no-store");
    }
    Page forbidden = browser.postRaw("/login", "a=b");
    assertThat(forbidden.headers().allValues("Cache-Control")).containsExactly("no-store");
  }

  @Test
  void ログインの_Cookie_と_CSRF_の_Cookie_は_画面のプログラムから読めず_期限を持たない() {
    HttpBrowser browser = new HttpBrowser(port);
    Page form = browser.get("/login");
    Page loggedIn = login(browser, testAccounts.customer("例 太郎", "taro@example.com"));

    assertThat(form.setCookies()).hasSize(1).allSatisfy(WebSecurityTest::assertSafeCookie);
    assertThat(loggedIn.setCookies()).hasSize(2).allSatisfy(WebSecurityTest::assertSafeCookie);
  }

  @Test
  void ログインのたびに_番号も_CSRF_の印も新しくなり_前の印では送れない() {
    HttpBrowser browser = new HttpBrowser(port);
    Credentials taro = testAccounts.customer("例 太郎", "taro@example.com");
    login(browser, taro);
    String firstSession = browser.cookie(HttpBrowser.SESSION_COOKIE).orElseThrow();
    String firstCsrf = browser.cookie(CSRF_COOKIE).orElseThrow();
    browser.get("/login");
    String oldForm = browser.csrf();

    login(browser, taro);

    assertThat(browser.cookie(HttpBrowser.SESSION_COOKIE))
        .isPresent()
        .get()
        .isNotEqualTo(firstSession);
    assertThat(browser.cookie(CSRF_COOKIE)).isPresent().get().isNotEqualTo(firstCsrf);
    assertThat(browser.postRaw("/login", HttpBrowser.form("_csrf", oldForm)).status())
        .isEqualTo(403);
    assertThat(countOf("accounts.login_session")).isEqualTo(1);
  }

  @Test
  void Spring_のセッションは作らない() {
    HttpBrowser browser = new HttpBrowser(port);
    login(browser, testAccounts.customer("例 太郎", "taro@example.com"));
    browser.get("/");

    assertThat(browser.cookie("JSESSIONID")).isEmpty();
  }

  @Test
  void 見た目のファイルは_長くブラウザーに残せる名前で配る() {
    Page page = new HttpBrowser(port).get("/");
    String css = page.body().replaceAll("(?s).*href=\"(/assets/[^\"]+\\.css)\".*", "$1");

    Page file = new HttpBrowser(port).get(css);

    assertThat(css).matches("/assets/app-[0-9a-f]{32}\\.css");
    assertThat(file.status()).isEqualTo(200);
    assertThat(file.headers().firstValue("Cache-Control")).hasValue("max-age=31536000");
    assertThat(file.headers().firstValue("X-Content-Type-Options")).hasValue("nosniff");
  }

  private static Page login(HttpBrowser browser, Credentials credentials) {
    Page page =
        browser.post("/login", "email", credentials.email(), "password", credentials.password());
    assertThat(page.status()).isEqualTo(302);
    return page;
  }

  private static void assertSafeCookie(String cookie) {
    assertThat(cookie)
        .contains("Path=/")
        .contains("HttpOnly")
        .contains("SameSite=Lax")
        .doesNotContain("Expires", "Max-Age");
  }
}
