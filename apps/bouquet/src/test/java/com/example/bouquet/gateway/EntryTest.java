package com.example.bouquet.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.storefrontui.StorefrontAddresses;
import java.net.http.HttpResponse;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

@Tag("u1")
@Tag("u3")
@DisplayName("入り口")
class EntryTest extends EntryTestApp {

  private static final String LOGIN = "/staff/login";
  private static final String ORDERS = "/staff/orders";
  private static final String SESSION_COOKIE = "bouquet-staff";
  private static final String CSRF_COOKIE = "bouquet-csrf";
  private static final int LIMIT = 100 * 1024;
  private static final Pattern INQUIRY = Pattern.compile("問い合わせの番号：([0-9a-z]{8})");
  private static final Pattern CLOCK_WORDS =
      Pattern.compile("clock|time|now|advance", Pattern.CASE_INSENSITIVE);

  @Autowired RequestMappingHandlerMapping requestMappingHandlerMapping;

  @Test
  @Tag("u7")
  @DisplayName("アプリが受け付けるアドレスに、時刻を読む、変える、進めるものはない（NFR7.5、TSD-14）")
  void exposesNoClockAddress() {
    Set<String> patterns = new LinkedHashSet<>();
    requestMappingHandlerMapping
        .getHandlerMethods()
        .keySet()
        .forEach(mapping -> patterns.addAll(mapping.getPatternValues()));
    // 試験のときだけ足す得意先の画面の代わりは、本番の jar に入らない
    patterns.removeIf(address -> address.startsWith("/probe/"));

    assertThat(patterns).isNotEmpty().noneMatch(address -> CLOCK_WORDS.matcher(address).find());
    for (String address : List.of("/actuator", "/actuator/env", "/staff/clock", "/clock")) {
      assertMovesToLogin(newClient().get(address), address);
    }
  }

  @Test
  @Tag("u7")
  @DisplayName("一覧にないアドレスは、書き忘れも含めてすべて、ログインなしでは S1 に移る。例外は延ばさない確かめの 1 つだけ（SD37）")
  void refusesEveryUnlistedAddress() {
    Set<String> patterns = new LinkedHashSet<>();
    requestMappingHandlerMapping
        .getHandlerMethods()
        .keySet()
        .forEach(mapping -> patterns.addAll(mapping.getPatternValues()));
    patterns.removeAll(StorefrontAddresses.ALL);
    assertThat(patterns).contains("/staff/session", "/staff/session/expiry");
    assertThat(PublicAddresses.ALL)
        .filteredOn(address -> address.startsWith("/staff"))
        .containsExactlyInAnyOrder(LOGIN, "/staff/session/expiry");
    // 番号を入れるアドレスは、架空の番号を入れて確かめる
    Set<String> unlisted = new LinkedHashSet<>();
    patterns.forEach(address -> unlisted.add(address.replaceAll("\\{[^}]+}", "0123456789abcdef")));
    unlisted.removeAll(
        List.of(
            LOGIN,
            "/staff/session/expiry",
            "/error",
            "/probe/open/form",
            "/probe/open/fault",
            "/probe/open/parts"));
    assertThat(unlisted).contains(ORDERS, "/staff/logout", "/staff/session", "/probe/forgotten");
    unlisted.addAll(
        List.of(
            "/staff",
            "/staff/login/",
            "/STAFF/LOGIN",
            "/nothing",
            "/h2-console",
            "/order/",
            "/order/A-0001",
            "/orders"));

    for (String address : unlisted) {
      EntryClient client = newClient();
      assertMovesToLogin(client.get(address), address);
      assertMovesToLogin(client.post(address, Map.of("a", "b")), address);
    }
  }

  @Test
  @DisplayName("でたらめなログイン中の印では、S1 に移る")
  void refusesUnknownSessionCookie() {
    EntryClient client = newClient();
    client.cookies.put(SESSION_COOKIE, "unknown");

    assertMovesToLogin(client.get(ORDERS), ORDERS);
  }

  @Test
  @DisplayName("ログインすると S2 に移り、開いた画面に名前が出る。S1 を開くと S2 に移る")
  void opensStaffScreensAfterLogin() {
    String password = registerStaff("login-ok");
    EntryClient client = newClient();

    HttpResponse<String> response = client.login("login-ok", password);

    assertThat(response.statusCode()).isEqualTo(303);
    assertThat(location(response)).isEqualTo(ORDERS);
    assertThat(client.get(ORDERS).statusCode()).isEqualTo(200);
    assertThat(client.get(ORDERS).body()).contains("架空 login-ok");
    assertThat(location(client.get(LOGIN))).isEqualTo(ORDERS);
  }

  @Test
  @DisplayName("名前が違っても、パスワードが違っても、同じ画面で断り、ログイン名を残す")
  void rejectsWithSameScreen() {
    registerStaff("login-ng");

    HttpResponse<String> wrongPassword = newClient().login("login-ng", "wrong-password");
    HttpResponse<String> unknownName = newClient().login("login-no", "wrong-password");

    assertThat(wrongPassword.statusCode()).isEqualTo(200);
    assertThat(wrongPassword.body())
        .contains("ログイン名かパスワードが違います", "value=\"login-ng\"")
        .doesNotContain("wrong-password");
    assertThat(withoutCsrf(unknownName.body()).replace("login-no", "login-ng"))
        .isEqualTo(withoutCsrf(wrongPassword.body()));
    assertThat(log()).contains("op=login kind=rejectedLogin").doesNotContain("login-ng");
  }

  @Test
  @DisplayName("ログアウトすると S1 に移り、前の印はもう使えない")
  void logoutEndsSession() {
    String password = registerStaff("logout");
    EntryClient client = newClient();
    client.login("logout", password);
    String oldSession = client.cookies.get(SESSION_COOKIE);
    assertThat(oldSession).isNotNull();

    HttpResponse<String> response =
        client.post("/staff/logout", Map.of("_csrf", client.csrf(ORDERS)));

    assertMovesToLogin(response, "/staff/logout");
    assertThat(client.cookies).doesNotContainKey(SESSION_COOKIE);
    client.cookies.put(SESSION_COOKIE, oldSession);
    assertMovesToLogin(client.get(ORDERS), ORDERS);
  }

  @Test
  @DisplayName("クッキーは 2 つだけで、どちらも設計の設定が付く。保存先には印そのものを置かない")
  void setsOnlyTwoHardenedCookies() {
    String password = registerStaff("cookies");
    EntryClient client = newClient();

    String csrfCookie = client.get(LOGIN).headers().firstValue("Set-Cookie").orElse("");
    HttpResponse<String> response = client.login("cookies", password);

    assertThat(client.cookies).containsOnlyKeys(CSRF_COOKIE, SESSION_COOKIE);
    List<String> all = response.headers().allValues("Set-Cookie");
    String sessionCookie =
        all.stream().filter(cookie -> cookie.startsWith(SESSION_COOKIE)).findFirst().orElse("");
    for (String cookie : List.of(csrfCookie, sessionCookie)) {
      assertThat(cookie)
          .contains("HttpOnly", "SameSite=Strict", "Path=/")
          .doesNotContain("Max-Age", "Expires", "Secure");
    }
    assertThat(
            database
                .sql("SELECT COUNT(*) FROM staff_session WHERE session_hash = :id")
                .param("id", client.cookies.get(SESSION_COOKIE))
                .query(Integer.class)
                .single())
        .isZero();
  }

  @Test
  @DisplayName("操作の確かめの値は、ログインとログアウトのときに新しくなる")
  void renewsCsrfAtLoginAndLogout() {
    String password = registerStaff("renew");
    EntryClient client = newClient();
    client.get(LOGIN);
    String before = client.cookies.get(CSRF_COOKIE);

    client.login("renew", password);
    String afterLogin = client.cookies.get(CSRF_COOKIE);
    client.post("/staff/logout", Map.of("_csrf", client.csrf(ORDERS)));
    String afterLogout = client.cookies.get(CSRF_COOKIE);

    assertThat(List.of(before, afterLogin, afterLogout)).doesNotHaveDuplicates();
  }

  @Test
  @DisplayName("操作の確かめの値がないか違うと、何もせずに、開き直すように示す")
  void refusesMissingOrWrongCsrf() {
    String password = registerStaff("csrf");
    EntryClient client = newClient();
    client.get(LOGIN);
    Map<String, String> missing = Map.of("loginName", "csrf", "password", password);
    Map<String, String> wrong =
        Map.of("loginName", "csrf", "password", password, "_csrf", newClient().csrf(LOGIN));

    for (Map<String, String> fields : List.of(missing, wrong)) {
      HttpResponse<String> response = client.post(LOGIN, fields);

      assertThat(response.statusCode()).isEqualTo(403);
      assertThat(response.body()).contains("画面を開き直して、もう一度お試しください");
      assertThat(client.cookies).doesNotContainKey(SESSION_COOKIE);
      assertDesignedHeaders(response);
    }
    assertThat(log()).contains("kind=refusedRequest reason=csrfMismatch");
  }

  @Test
  @DisplayName("100 KB までは受け取り、超えるか長さが示されなければ、得意先の画面のまま断る")
  void refusesTooLargeRequest() {
    EntryClient client = newClient();
    String csrf = client.csrf(LOGIN);
    int overhead = EntryClient.encode(Map.of("_csrf", csrf, "text", "")).length();
    Map<String, String> justFits = Map.of("_csrf", csrf, "text", "a".repeat(LIMIT - overhead));
    Map<String, String> tooLarge = Map.of("_csrf", csrf, "text", "a".repeat(LIMIT - overhead + 1));

    assertThat(client.post("/probe/open/form", justFits).statusCode()).isEqualTo(200);
    for (HttpResponse<String> response :
        List.of(
            client.post("/probe/open/form", tooLarge),
            client.postWithoutLength("/probe/open/form", Map.of("_csrf", csrf, "text", "a")))) {
      assertThat(response.statusCode()).isEqualTo(413);
      assertStorefrontError(response);
    }
    assertThat(log()).contains("kind=refusedRequest reason=tooLarge");
  }

  @Test
  @DisplayName("得意先の画面の故障は、S1 に移らず、もう一度試す文と番号を示し、記録と番号が合う")
  void showsStorefrontFaultWithInquiryNumber() {
    HttpResponse<String> response = newClient().get("/probe/open/fault?text=FAULT-MARK");

    assertThat(response.statusCode()).isEqualTo(500);
    assertStorefrontError(response);
    assertThat(response.body()).contains("もう一度お試しください").doesNotContain("FAULT-MARK");
    String line = logLine(inquiryNumber(response));
    assertThat(line)
        .matches(
            "\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}\\.\\d{3}\\+09:00 ERROR id=[0-9a-z]{8} "
                + "op=breakStorage kind=fault cause=\\w+ .*state=22018 .*")
        .contains("at=ProbeController.breakStorage:");
  }

  @Test
  @DisplayName("ログイン中かを確かめるときに故障したら、画面の中身を出さず、もう一度試すように示す")
  void gateFaultNeverOpensScreen() {
    String password = registerStaff("gate-fault");
    EntryClient client = newClient();
    client.login("gate-fault", password);

    HttpResponse<String> response = whileSessionsAreBroken(() -> client.get(ORDERS));

    assertThat(response.statusCode()).isEqualTo(500);
    assertThat(response.body()).contains("もう一度お試しください").doesNotContain("受注一覧");
    assertThat(logLine(inquiryNumber(response))).contains("op=checkSession kind=fault");
    assertDesignedHeaders(response);
  }

  @Test
  @DisplayName("ログインの途中で故障したら、ログイン名を残して、もう一度試すように示す")
  void loginFaultKeepsInput() {
    String password = registerStaff("login-fault");
    EntryClient client = newClient();
    Map<String, String> fields =
        Map.of("_csrf", client.csrf(LOGIN), "loginName", "login-fault", "password", password);

    HttpResponse<String> response = whileSessionsAreBroken(() -> client.post(LOGIN, fields));

    assertThat(response.statusCode()).isEqualTo(500);
    assertThat(response.body())
        .contains("もう一度お試しください", "value=\"login-fault\"")
        .doesNotContain(password);
    assertThat(logLine(inquiryNumber(response))).contains("op=login kind=fault");
  }

  @Test
  @DisplayName("どの種類の画面にも、設計の設定が付く")
  void everyKindOfScreenHasDesignedHeaders() {
    EntryClient client = newClient();

    assertDesignedHeaders(client.get("/"));
    assertDesignedHeaders(client.get(LOGIN));
    assertDesignedHeaders(client.get(ORDERS));
    assertDesignedHeaders(client.get("/error"));
    assertDesignedHeaders(client.get("/probe/open/nothing"));
    assertDesignedHeaders(client.get("/staff/login;a=b"));
    assertDesignedHeaders(client.send("PUT", "/probe/open/fault"));
  }

  @Test
  @DisplayName("誤りの画面のアドレスを直接開いても、番号も理由もない画面だけを示す")
  void errorAddressShowsNothing() {
    HttpResponse<String> response = newClient().get("/error");

    assertThat(response.statusCode()).isEqualTo(404);
    assertStorefrontError(response);
    assertThat(response.body()).doesNotContain("問い合わせの番号");
  }

  @Test
  @DisplayName("成功、誤り、故障のどれでも、目印の値と秘密が記録に残らない")
  void logNeverContainsValues() {
    String password = registerStaff("MARK-name");
    EntryClient client = newClient();
    client.cookies.put("other", "MARK-cookie");
    client.login("MARK-wrong", "MARK-password");
    client.login("MARK-name", password);
    client.get("/probe/open/fault?text=MARK-value");
    client.get("/probe/open/nothing?text=MARK-query");
    client.get("/staff/login;a=MARK-path?text=MARK-query");
    client.send("MARK", LOGIN);
    client.post(LOGIN, Map.of("loginName", "MARK-csrf"));

    assertThat(log())
        .contains("kind=fault", "op=login kind=done")
        .doesNotContain("MARK", password, client.cookies.get(SESSION_COOKIE));
  }

  private void assertMovesToLogin(HttpResponse<String> response, String address) {
    assertThat(response.statusCode()).as(address).isEqualTo(303);
    assertThat(location(response)).as(address).isEqualTo(LOGIN);
    assertThat(response.body()).as(address).isEmpty();
  }

  private static void assertStorefrontError(HttpResponse<String> response) {
    assertThat(response.headers().firstValue("Location")).isEmpty();
    assertThat(response.body())
        .contains("data-testid=\"storefront-error\"")
        .doesNotContain("ログイン", "/staff");
    assertDesignedHeaders(response);
  }

  private static void assertDesignedHeaders(HttpResponse<String> response) {
    Map.of(
            "Content-Security-Policy",
            "default-src 'none'; script-src 'self'; style-src 'self'; img-src 'self'; "
                + "connect-src 'self'; form-action 'self'; base-uri 'none'; frame-ancestors 'none'",
            "X-Frame-Options",
            "DENY",
            "X-Content-Type-Options",
            "nosniff",
            "Referrer-Policy",
            "same-origin",
            "Cache-Control",
            "no-store")
        .forEach((name, value) ->
            assertThat(response.headers().allValues(name))
                .as(response.request().uri().getPath() + " の " + name)
                .containsExactly(value));
  }

  /** ログイン中の状態の表を一時的に使えなくし、保存先の故障を起こす。 */
  private <T> T whileSessionsAreBroken(java.util.function.Supplier<T> operation) {
    database.sql("ALTER TABLE staff_session RENAME TO staff_session_away").update();
    try {
      return operation.get();
    } finally {
      database.sql("ALTER TABLE staff_session_away RENAME TO staff_session").update();
    }
  }

  private static String inquiryNumber(HttpResponse<String> response) {
    Matcher inquiry = INQUIRY.matcher(response.body());
    assertThat(inquiry.find()).as("問い合わせの番号がある").isTrue();
    return inquiry.group(1);
  }

  private static String logLine(String id) {
    List<String> lines = log().lines().filter(line -> line.contains("id=" + id)).toList();
    assertThat(lines).hasSize(1);
    return lines.getFirst();
  }

  private static String withoutCsrf(String page) {
    return page.replaceAll("name=\"_csrf\"[^>]*>", "");
  }
}
