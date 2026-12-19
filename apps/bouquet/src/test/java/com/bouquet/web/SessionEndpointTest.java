package com.bouquet.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.shared.Role;
import com.bouquet.shared.SessionToken;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.HttpBrowser;
import com.bouquet.testing.HttpBrowser.Page;
import com.bouquet.testing.TestAccounts;
import com.bouquet.testing.TestClock;
import java.time.OffsetDateTime;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

/** 期限を読む、延ばす、ログアウトのアドレスを、HTTP で確かめます（BR11.1、BR11.2、NFR5.12、NFR8.12）。 */
@Tag("u2")
class SessionEndpointTest extends DatabaseTest {

  private static final OffsetDateTime START = TestClock.DEFAULT_NOW;
  private static final Pattern CSRF = Pattern.compile("\"csrf\":\"([^\"]+)\"");

  @Autowired private TestAccounts testAccounts;

  private SessionToken token;
  private HttpBrowser browser;

  @BeforeEach
  void 得意先でログインする() {
    token = testAccounts.loggedInCustomer();
    browser = new HttpBrowser(port).withSession(token);
  }

  @Test
  void 期限を読むと_残りの秒の数と印だけを返し_期限は延びない() {
    testClock.set(START.plusMinutes(30));

    Page answer = browser.get("/session");

    assertThat(answer.status()).isEqualTo(200);
    assertThat(answer.body())
        .matches(
            "\\{\"secondsUntilWarning\":5100,\"secondsUntilExpiry\":5400,\"csrf\":\"[^\"]+\"}");
    assertThat(answer.headers().allValues("Cache-Control")).containsExactly("no-store");
    assertThat(answer.headers().firstValue("Access-Control-Allow-Origin")).isEmpty();
    assertThat(lastActivity()).isEqualTo(START);
  }

  @Test
  void 読んだ印を付けて送ると_2_時間に延びる() {
    testClock.set(START.plusMinutes(116));

    Page answer = extend(csrfOf(browser.get("/session")));

    assertThat(answer.status()).isEqualTo(200);
    assertThat(answer.body())
        .isEqualTo("{\"secondsUntilWarning\":6900,\"secondsUntilExpiry\":7200}");
    assertThat(lastActivity()).isEqualTo(START.plusMinutes(116));
  }

  @Test
  void 切れていると_401_と_expired_だけを返し_延びない() {
    browser.get("/login");
    testClock.set(START.plusHours(2));

    for (Page answer : new Page[] {browser.get("/session"), extend(browser.csrf())}) {
      assertThat(answer.status()).isEqualTo(401);
      assertThat(answer.body()).isEqualTo("expired");
    }
    assertThat(lastActivity()).isEqualTo(START);
  }

  @Test
  void ログインがない人と停止されたスタッフには_401_と_none_だけを返す() {
    HttpBrowser staff = new HttpBrowser(port).withSession(testAccounts.loggedInStaff(Role.FLORIST));
    jdbc.update("update accounts.staff_member set active = false");

    for (HttpBrowser nobody : new HttpBrowser[] {new HttpBrowser(port), staff}) {
      nobody.get("/login");
      for (Page answer : new Page[] {nobody.get("/session"), nobody.post("/session/extend")}) {
        assertThat(answer.status()).isEqualTo(401);
        assertThat(answer.body()).isEqualTo("none");
      }
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"/session/extend", "/logout", "/staff/logout"})
  void リンクを開いても_印のない送信でも_何も変わらない(String path) {
    browser.get("/login");
    testClock.set(START.plusMinutes(10));

    assertThat(browser.get(path).status()).isEqualTo(404);
    assertThat(browser.postRaw(path, "").status()).isEqualTo(403);
    assertThat(browser.postRaw(path, "_csrf=chigau").status()).isEqualTo(403);

    assertThat(lastActivity()).isEqualTo(START);
    assertThat(browser.get("/session").status()).isEqualTo(200);
  }

  @Test
  void ほかの画面でログインし直した後でも_読み直した印で延ばせる() {
    browser = new HttpBrowser(port);
    var jiro = testAccounts.customer("例 次郎", "jiro@example.com");
    browser.post("/login", "email", jiro.email(), "password", jiro.password());
    browser.get("/");
    String oldCsrf = browser.csrf();
    browser.post("/login", "email", jiro.email(), "password", jiro.password());

    assertThat(extend(oldCsrf).status()).isEqualTo(403);
    assertThat(extend(csrfOf(browser.get("/session"))).status()).isEqualTo(200);
  }

  @Test
  void 得意先がログアウトすると_番号と_Cookie_が消えて印が替わり_商品一覧で知らせる() {
    browser.get("/login");
    String oldCsrf = browser.csrf();

    Page out = browser.post("/logout");

    assertThat(out.status() + " " + out.location()).isEqualTo("302 /?notice=logged-out");
    assertThat(out.setCookies())
        .anySatisfy(cookie -> assertThat(cookie).contains("BOUQUET_SESSION=;", "Max-Age=0"))
        .anySatisfy(cookie -> assertThat(cookie).startsWith("XSRF-TOKEN="));
    assertThat(countOf("accounts.login_session")).isZero();
    assertThat(browser.postRaw("/login", HttpBrowser.form("_csrf", oldCsrf)).status())
        .isEqualTo(403);
    assertThat(browser.get(out.location()).body())
        .contains("ログアウトしました。", "data-testid=\"to-login\"");
    assertThat(new HttpBrowser(port).withSession(token).get("/session").status()).isEqualTo(401);
  }

  @Test
  void スタッフがログアウトすると_スタッフのログインの画面で知らせる() {
    HttpBrowser staff = new HttpBrowser(port).withSession(testAccounts.loggedInStaff(Role.FLORIST));

    Page out = staff.post("/staff/logout");

    assertThat(out.location()).isEqualTo("/staff/login?notice=logged-out");
    assertThat(staff.get(out.location()).body()).contains("ログアウトしました。");
  }

  @Test
  void 切れた後にログアウトしても_同じ結果になる() {
    browser.get("/login");
    testClock.set(START.plusHours(3));

    assertThat(browser.post("/logout").location()).isEqualTo("/?notice=logged-out");
    browser.get("/login"); // 印はログアウトのたびに変わるので、新しい印を受け取る
    assertThat(browser.post("/logout").location()).isEqualTo("/?notice=logged-out");
  }

  @Test
  void ログアウトに失敗すると_知らせて_ログインしたままにする() {
    browser.get("/");
    jdbc.execute(
        """
        create function public.break_delete() returns trigger language plpgsql as
        $$ begin raise exception 'こわしました'; end $$;
        create trigger break_delete before delete on accounts.login_session
          for each row execute function public.break_delete()
        """);
    Page failed;
    try {
      failed = browser.post("/logout");
    } finally {
      jdbc.execute("drop function public.break_delete() cascade");
    }

    assertThat(failed.status()).isEqualTo(500);
    assertThat(failed.body()).contains("ログアウトできませんでした。もう一度お試しください。", "問い合わせ番号");
    assertThat(failed.setCookies()).noneMatch(cookie -> cookie.startsWith("BOUQUET_SESSION"));
    assertThat(browser.get("/session").status()).isEqualTo(200);
    assertThat(browser.post("/logout").status()).isEqualTo(302);
  }

  private Page extend(String csrf) {
    return browser.postRaw("/session/extend", HttpBrowser.form("_csrf", csrf));
  }

  private static String csrfOf(Page answer) {
    Matcher found = CSRF.matcher(answer.body());
    assertThat(found.find()).isTrue();
    return found.group(1);
  }

  private OffsetDateTime lastActivity() {
    return jdbc.queryForObject(
            """
            select last_activity_at from accounts.login_session order by last_activity_at limit 1
            """,
            OffsetDateTime.class)
        .withOffsetSameInstant(START.getOffset());
  }
}
