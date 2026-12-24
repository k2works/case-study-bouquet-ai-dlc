package bouquet.staffweb;

import static bouquet.testing.WebClient.locationOf;
import static org.assertj.core.api.Assertions.assertThat;

import bouquet.testing.Staff;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import bouquet.testing.WebClient;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.Socket;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

@Tag("u1")
@DisplayName("入口と関門（US2.2、BR3.5、BR3.8、BR3.9、NFR3、NFR5、NFR6.1）")
class EntryTest {
  private static final String NOW = "2026-04-06T00:20:00Z";
  private static final String SESSION = "bouquet_pure_staff";
  private static final String CSRF = "bouquet_pure_csrf";

  private static TestDatabase database;
  private static TestApp app;
  private static TestClock clock;

  private WebClient browser;

  @BeforeAll
  static void start() {
    database = TestDatabase.migrated();
    clock = new TestClock(NOW);
    app = TestApp.web(database.app(), clock);
    Staff.createSatoWithPassword(app);
  }

  @AfterAll
  static void stop() {
    app.close();
  }

  @BeforeEach
  void open() {
    clock.set(NOW);
    browser = new WebClient(app.port());
  }

  // ---- 宛先と大きさ ----

  @Test
  @DisplayName("宛先が localhost か 127.0.0.1 でなければ断る（NFR6.1）")
  void rejectsOtherHosts() throws IOException {
    assertThat(statusForHost("evil.example")).isEqualTo(400);
    assertThat(statusForHost("localhost.evil.example")).isEqualTo(400);
    assertThat(statusForHost("localhost:" + app.port())).isEqualTo(200);
    assertThat(statusForHost("127.0.0.1:" + app.port())).isEqualTo(200);
  }

  @Test
  @DisplayName("1 MB を超える要求は断る（NFR3.4）")
  void rejectsLargeRequest() {
    browser.get("/login");

    assertThat(browser.post("/login", "staffId", "a".repeat(1_100_000)).statusCode())
        .isEqualTo(413);
    var withoutLength =
        BodyPublishers.ofInputStream(
            () -> new ByteArrayInputStream("a".repeat(1_100_000).getBytes(StandardCharsets.UTF_8)));
    assertThat(browser.postBody("/login", withoutLength).statusCode()).isEqualTo(413);
  }

  @Test
  @DisplayName("読み取れない形の要求は、仕組みの失敗ではなく、入力の誤りとして断る")
  void rejectsMalformedRequest() {
    var response = browser.postBody("/login", BodyPublishers.ofString("staffId=%zz"));

    assertThat(response.statusCode()).isEqualTo(400);
    assertThat(response.body()).contains("送られた内容を読み取れませんでした。", "問い合わせ番号");
  }

  // ---- 合言葉 ----

  @Test
  @DisplayName("合言葉のない操作、ほかの値の合言葉は断る（NFR3.3）")
  void requiresCsrfToken() {
    browser.get("/login");
    var fields = new String[] {"staffId", Staff.SATO, "password", Staff.PASSWORD};

    assertThat(browser.postWithoutCsrf("/login", fields).statusCode()).isEqualTo(403);
    assertThat(browser.postWithoutCsrf("/login", "staffId", "sato", "_csrf", "wrong").statusCode())
        .isEqualTo(403);
    assertThat(browser.cookie(SESSION)).isNull();
    assertThat(browser.post("/login", fields).statusCode()).isEqualTo(303);
  }

  @Test
  @DisplayName("合言葉は、ログインとログアウトで新しくなる")
  void renewsCsrfToken() {
    browser.get("/login");
    var first = browser.cookie(CSRF);
    browser.logIn(Staff.SATO, Staff.PASSWORD);
    browser.get("/basic-info/items");
    var second = browser.cookie(CSRF);
    browser.post("/logout");
    browser.get("/login");

    assertThat(List.of(first, second, browser.cookie(CSRF))).doesNotHaveDuplicates();
  }

  // ---- ログインの要る入口 ----

  @Test
  @DisplayName("ログインの画面と操作、健康の確かめ、見た目のファイルのほかは、どの入口もログインを求める（NFR3.1）")
  void protectsEveryEntry() {
    var opened = new ArrayList<String>();
    var openedToCustomers = new ArrayList<String>();
    var checked = 0;
    for (var mapping : app.get(RequestMappingHandlerMapping.class).getHandlerMethods().keySet()) {
      for (var pattern : mapping.getPatternValues()) {
        for (var method : mapping.getMethodsCondition().getMethods()) {
          var path = pattern.replaceAll("\\{[^}]+}", "X");
          // 得意先の入口（/shop）は、担当者のログインではなく、得意先のログインを求める（U5）。
          var isShop = pattern.equals("/shop") || pattern.startsWith("/shop/");
          var loginPath = isShop ? "/shop/login" : "/login";
          browser.get(loginPath);
          var response =
              method.name().equals("GET") ? browser.get(path) : browser.post(path, "name", "x");
          var isRejected =
              response.statusCode() == 401
                  || (response.statusCode() == 303 && locationOf(response).startsWith(loginPath));
          if (!isRejected) {
            (isShop ? openedToCustomers : opened).add(method + " " + pattern);
          }
          checked++;
        }
      }
    }

    assertThat(opened)
        .containsExactlyInAnyOrder(
            "GET /login", "POST /login", "GET /health/live", "GET /health/ready");
    assertThat(openedToCustomers)
        .containsExactlyInAnyOrder(
            "GET /shop/login", "POST /shop/login", "GET /shop/register", "POST /shop/register");
    assertThat(checked).isGreaterThan(opened.size() + openedToCustomers.size());
    assertThat(browser.get("/no-such-page").statusCode()).isEqualTo(303);
  }

  @Test
  @DisplayName("ログインすると Cookie を渡し、開こうとした画面へ進む（NFR5.2、NFR3.6）")
  void logsIn() {
    var rejected = browser.get("/basic-info/suppliers?page=2");
    assertThat(locationOf(rejected))
        .isEqualTo("/login?reason=not-logged-in&next=%2Fbasic-info%2Fsuppliers%3Fpage%3D2");
    var page = browser.get(locationOf(rejected));
    assertThat(page.body()).contains("ログインしてください。", "/basic-info/suppliers?page=2");

    var response =
        browser.post(
            "/login",
            "staffId",
            "ＳＡＴＯ ",
            "password",
            Staff.PASSWORD,
            "next",
            "/basic-info/suppliers?page=2");

    assertThat(response.statusCode()).isEqualTo(303);
    assertThat(locationOf(response)).isEqualTo("/basic-info/suppliers?page=2");
    assertThat(response.headers().allValues("Set-Cookie"))
        .anySatisfy(cookie ->
            assertThat(cookie)
                .startsWith(SESSION + "=")
                .contains("Path=/", "HttpOnly", "SameSite=Lax")
                .doesNotContain("Max-Age", "Expires", "Secure"));
    assertThat(browser.get("/basic-info/suppliers").body()).contains("ログイン中: 佐藤");
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "https://evil.example/", "//evil.example/", "/\\evil.example/", "/login", "/logout",
        "/no-such-page", "/basic-info/items\r\nX: y", "javascript:alert(1)", "basic-info/items", ""
      })
  @DisplayName("外の場所や、登録されていない画面へは進まず、基本情報へ進む（NFR3.6）")
  void ignoresUnknownNext(String next) {
    browser.get("/login");

    var response =
        browser.post("/login", "staffId", Staff.SATO, "password", Staff.PASSWORD, "next", next);

    assertThat(locationOf(response)).isEqualTo("/basic-info/products");
  }

  @Test
  @DisplayName("違うパスワードでは理由だけを示し、担当者 ID を残してパスワードを空にする（AC2.2.1）")
  void keepsStaffIdAfterFailure() {
    var response = browser.logIn("suzuki", "himitsu-no-kotoba");

    assertThat(response.statusCode()).isEqualTo(401);
    assertThat(response.body())
        .contains("担当者IDかパスワードが違います。", "value=\"suzuki\"")
        .doesNotContain("himitsu-no-kotoba");
    assertThat(browser.logIn("", "").body()).contains("担当者IDを入れてください。", "パスワードを入れてください。");
  }

  @Test
  @DisplayName("8 時間操作がなければ理由を示してログインを求める。途中の保存も行わない（BR3.8）")
  void endsIdleSession() {
    browser.logIn(Staff.SATO, Staff.PASSWORD);
    browser.get("/basic-info/suppliers/new");
    clock.advance(Duration.ofHours(8));

    var response = browser.post("/basic-info/suppliers/new", "name", "花の市場", "contact", "03");

    assertThat(locationOf(response)).isEqualTo("/login?reason=session-expired");
    assertThat(browser.get(locationOf(response)).body())
        .contains("8時間操作がなかったため、ログインし直してください。記録していない入力は残っていません。");
    assertThat(browser.cookie(SESSION)).isNull();
    assertThat(
            database.asOwner().sql("SELECT count(*) FROM supplier").query(Integer.class).single())
        .isZero();
  }

  @Test
  @DisplayName("残り時間の問い合わせは期限を延ばさず、「続ける」は延ばす（BR3.8）")
  void asksRemainingTimeWithoutExtending() {
    browser.logIn(Staff.SATO, Staff.PASSWORD);
    browser.get("/basic-info/suppliers");
    clock.advance(Duration.ofHours(7));
    assertThat(browser.get("/session/remaining").body()).isEqualTo("3600");
    clock.advance(Duration.ofMinutes(55));
    assertThat(browser.get("/session/remaining").body()).isEqualTo("300");

    assertThat(browser.post("/session/extend").statusCode()).isEqualTo(204);
    assertThat(browser.get("/session/remaining").body()).isEqualTo("28800");
    clock.advance(Duration.ofHours(8));
    assertThat(browser.get("/session/remaining").statusCode()).isEqualTo(401);
    assertThat(browser.post("/session/extend").statusCode()).isEqualTo(401);
  }

  @Test
  @DisplayName("ログアウトすると、前の Cookie の値でも入れない（NFR5.2）")
  void logsOut() {
    browser.logIn(Staff.SATO, Staff.PASSWORD);
    browser.get("/basic-info/suppliers");
    var token = browser.cookie(SESSION);

    assertThat(locationOf(browser.post("/logout"))).isEqualTo("/login");

    assertThat(browser.cookie(SESSION)).isNull();
    browser.setCookie(SESSION, token);
    assertThat(locationOf(browser.get("/basic-info/suppliers"))).startsWith("/login");
    assertThat(locationOf(browser.post("/logout"))).isEqualTo("/login");
  }

  @Test
  @DisplayName("ログインの状態は自分の表だけで持ち、サーブレットの標準の状態を作らない")
  void neverCreatesServletSession() {
    browser.logIn(Staff.SATO, Staff.PASSWORD);
    browser.get("/basic-info/suppliers");

    assertThat(browser.cookie("JSESSIONID")).isNull();
  }

  // ---- 見た目と守り ----

  @Test
  @DisplayName("失敗の画面と見た目のファイルも含めて、守りのヘッダーを付ける（NFR3.5）")
  void addsSecurityHeaders() {
    browser.logIn(Staff.SATO, Staff.PASSWORD);
    var screen = browser.get("/basic-info/products");
    var notFound = browser.get("/no-such-page");
    var forbidden = browser.postWithoutCsrf("/logout");
    var anonymous = new WebClient(app.port());
    var asset = anonymous.get(assetIn(anonymous.get("/login").body()));

    for (var response : List.of(screen, notFound, forbidden, asset)) {
      assertThat(header(response, "Content-Security-Policy"))
          .isEqualTo(
              "default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self';"
                  + " object-src 'none'; base-uri 'none'; form-action 'self';"
                  + " frame-ancestors 'none'");
      assertThat(header(response, "X-Content-Type-Options")).isEqualTo("nosniff");
      assertThat(header(response, "Referrer-Policy")).isEqualTo("same-origin");
      assertThat(header(response, "Server")).isEmpty();
    }
    for (var response : List.of(screen, notFound, forbidden)) {
      assertThat(header(response, "Cache-Control")).isEqualTo("no-store");
    }
    assertThat(asset.statusCode()).isEqualTo(200);
    assertThat(header(asset, "Cache-Control")).contains("max-age=31536000");
  }

  @Test
  @DisplayName("ない画面には、基本情報へのリンクと問い合わせ番号を示し、中身のエラーは出さない（NFR10.2）")
  void showsNotFoundPage() {
    browser.logIn(Staff.SATO, Staff.PASSWORD);

    var response = browser.get("/no-such-page");

    assertThat(response.statusCode()).isEqualTo(404);
    assertThat(response.body())
        .contains("ページが見つかりません。", "/basic-info/products", "問い合わせ番号")
        .doesNotContain("Exception", "springframework");
    assertThat(browser.send("DELETE", "/basic-info/items").statusCode()).isIn(403, 405);
  }

  private int statusForHost(String host) throws IOException {
    try (var socket = new Socket(InetAddress.getLoopbackAddress(), app.port())) {
      var request = "GET /login HTTP/1.1\r\nHost: " + host + "\r\nConnection: close\r\n\r\n";
      socket.getOutputStream().write(request.getBytes(StandardCharsets.US_ASCII));
      var answer = new String(socket.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
      return Integer.parseInt(answer.split(" ", 3)[1]);
    }
  }

  private static String header(HttpResponse<?> response, String name) {
    return response.headers().firstValue(name).orElse("");
  }

  private static String assetIn(String html) {
    var start = html.indexOf("/assets/");
    return start < 0 ? "/assets/none" : html.substring(start, html.indexOf('"', start));
  }
}
