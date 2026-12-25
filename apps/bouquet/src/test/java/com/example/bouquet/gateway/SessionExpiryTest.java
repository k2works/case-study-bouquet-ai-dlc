package com.example.bouquet.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.TestPasswords;
import com.example.bouquet.TestPhotos;
import com.example.bouquet.staffaccess.application.ExpiryCheck;
import com.example.bouquet.staffui.BreakablePendingPhotos;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

@Tag("u7")
@DisplayName("延ばさない確かめと S1 の理由")
class SessionExpiryTest extends EntryTestApp {

  private static final String LOGIN = "/staff/login";
  private static final String EXPIRY = "/staff/session/expiry";
  private static final String SESSION_COOKIE = "bouquet-staff";
  private static final String EXPIRED_TEXT = "30 分操作がなかったため、ログアウトしました。もう一度ログインしてください";
  private static final String SUSPENDED_TEXT = "続けて誤ったため、しばらくログインできません";
  private static final String REJECTED_TEXT = "ログイン名かパスワードが違います";
  private static final OffsetDateTime TEN = OffsetDateTime.parse("2026-12-19T10:00:00+09:00");

  @Autowired BreakablePendingPhotos pendingPhotos;

  @Test
  @DisplayName("ログイン中なら active と残りの時間だけを返し、最後に操作した日時を進めない（BR34.8）")
  void answersActiveWithoutExtending() {
    EntryClient client = loggedInAt(TEN);

    HttpResponse<String> answer = at(TEN.plusMinutes(10), () -> client.get(EXPIRY));

    assertThat(answer.statusCode()).isEqualTo(200);
    assertThat(answer.headers().firstValue("Content-Type").orElse(""))
        .startsWith("application/json");
    assertThat(answer.headers().allValues("Cache-Control")).containsExactly("no-store");
    assertThat(answer.body()).isEqualTo("{\"state\":\"active\",\"remainingMillis\":1200000}");
    assertThat(answer.headers().allValues("Set-Cookie")).isEmpty();
    assertThat(staffAccess.checkExpiry(client.cookies.get(SESSION_COOKIE), TEN.plusMinutes(10)))
        .isEqualTo(new ExpiryCheck.Active(Duration.ofMinutes(20)));
  }

  @Test
  @DisplayName("30 分の時間切れと利用を止めた人は、同じ ended で、クッキーを消し、写真を捨てる（SD37）")
  void answersEndedAlike() {
    EntryClient expired = loggedInAt(TEN);
    holdPhoto(expired);
    String stoppedName = "expiry-stop-" + UUID.randomUUID();
    EntryClient stopped = newClient();
    String password = registerStaff(stoppedName);
    at(TEN, () -> stopped.login(stoppedName, password));
    // disableStaff は行も消すので、行が残ったまま利用を止めた状態（BR35.1）を、保存先で直接作る
    database
        .sql("UPDATE staff_account SET active = FALSE WHERE login_name = :name")
        .param("name", stoppedName)
        .update();
    int held = pendingPhotos.count();

    HttpResponse<String> timedOut = at(TEN.plusMinutes(30), () -> expired.get(EXPIRY));
    HttpResponse<String> disabled = at(TEN.plusMinutes(1), () -> stopped.get(EXPIRY));

    for (HttpResponse<String> answer : java.util.List.of(timedOut, disabled)) {
      assertThat(answer.statusCode()).isEqualTo(200);
      assertThat(answer.body()).isEqualTo("{\"state\":\"ended\"}");
      assertThat(clearsSessionCookie(answer)).isTrue();
    }
    assertThat(pendingPhotos.count()).isEqualTo(held - 1);
  }

  @Test
  @DisplayName("ログインしていなければ notLoggedIn。印が届いたときだけクッキーを消す（BR34.10）")
  void answersNotLoggedIn() {
    EntryClient withCookie = newClient();
    withCookie.cookies.put(SESSION_COOKIE, "unknown-" + UUID.randomUUID());

    HttpResponse<String> unknown = withCookie.get(EXPIRY);
    HttpResponse<String> none = newClient().get(EXPIRY);

    assertThat(unknown.body()).isEqualTo("{\"state\":\"notLoggedIn\"}");
    assertThat(clearsSessionCookie(unknown)).isTrue();
    assertThat(none.body()).isEqualTo("{\"state\":\"notLoggedIn\"}");
    assertThat(clearsSessionCookie(none)).isFalse();
  }

  @Test
  @DisplayName("確かめの値のない POST は 403、値を付けた POST は 405（SD37）")
  void refusesPost() {
    EntryClient client = loggedInAt(TEN);
    String csrf = at(TEN, () -> client.csrf("/staff/orders"));

    assertThat(at(TEN, () -> client.post(EXPIRY, Map.of())).statusCode()).isEqualTo(403);
    assertThat(at(TEN, () -> client.post(EXPIRY, Map.of("_csrf", csrf))).statusCode())
        .isEqualTo(405);
  }

  @Test
  @DisplayName("S1 は、理由の値がちょうど expired のときだけ 30 分の文を、操作の場所を移す印と一緒に示す（SD35、NFR9.22）")
  void showsExpiredTextOnlyForExactReason() {
    HttpResponse<String> expired = newClient().get(LOGIN + "?reason=expired");
    HttpResponse<String> none = newClient().get(LOGIN);

    assertThat(expired.statusCode()).isEqualTo(200);
    assertThat(expired.body())
        .contains(EXPIRED_TEXT)
        .containsPattern(Pattern.compile("data-focus-on-load[^>]*data-testid=\"login-expired\""));
    assertThat(none.body()).doesNotContain(EXPIRED_TEXT, "login-expired");
  }

  @ParameterizedTest
  @ValueSource(strings = {"Expired", "expired ", "<script>alert(1)</script>", "x"})
  @DisplayName("ほかの理由の値は、理由なしの S1 と同じで、値は画面に写らない")
  void ignoresOtherReasons(String reason) {
    String value = reason.equals("x") ? "x".repeat(1_000) : reason;
    String encoded = java.net.URLEncoder.encode(value, java.nio.charset.StandardCharsets.UTF_8);

    HttpResponse<String> answer = newClient().get(LOGIN + "?reason=" + encoded);

    assertThat(answer.statusCode()).isEqualTo(200);
    assertThat(withoutCsrf(answer.body())).isEqualTo(withoutCsrf(newClient().get(LOGIN).body()));
    assertThat(answer.body()).doesNotContain(EXPIRED_TEXT, "<script>alert", "x".repeat(1_000));
  }

  @Test
  @DisplayName("S1 を開いたとき、30 分の時間切れの印が届いていれば、クッキーを消し、写真を捨て、30 分の文を示す（BR34.8）")
  void cleansUpWhenOpeningLoginAfterTimeout() {
    EntryClient client = loggedInAt(TEN);
    holdPhoto(client);
    int held = pendingPhotos.count();

    HttpResponse<String> answer = at(TEN.plusMinutes(31), () -> client.get(LOGIN));

    assertThat(answer.statusCode()).isEqualTo(200);
    assertThat(answer.body()).contains(EXPIRED_TEXT);
    assertThat(clearsSessionCookie(answer)).isTrue();
    assertThat(pendingPhotos.count()).isEqualTo(held - 1);
  }

  @Test
  @DisplayName("片付けた S1 の操作の確かめの値で、そのままログインできる（新しくしたクッキーと画面の値が合う）")
  void logsInFromCleanedLoginScreen() {
    String loginName = "expiry-again-" + UUID.randomUUID();
    String password = registerStaff(loginName);
    EntryClient client = newClient();
    client.cookies.put(SESSION_COOKIE, "unknown-" + UUID.randomUUID());

    HttpResponse<String> screen = client.get(LOGIN);
    String csrf = EntryClient.csrfIn(screen.body());
    HttpResponse<String> answer =
        client.post(LOGIN, Map.of("_csrf", csrf, "loginName", loginName, "password", password));

    assertThat(clearsSessionCookie(screen)).isTrue();
    assertThat(answer.statusCode()).isEqualTo(303);
    assertThat(location(answer)).isEqualTo("/staff/orders");
  }

  @Test
  @DisplayName("ログイン中に S1 を開くと、理由の値に関わらず S2 に移り、状態は終わらない（W44）")
  void keepsSessionWhenOpeningLoginWhileActive() {
    EntryClient client = loggedInAt(TEN);

    HttpResponse<String> answer =
        at(TEN.plusMinutes(1), () -> client.get(LOGIN + "?reason=expired"));

    assertThat(location(answer)).isEqualTo("/staff/orders");
    assertThat(clearsSessionCookie(answer)).isFalse();
    assertThat(at(TEN.plusMinutes(2), () -> client.get("/staff/orders")).statusCode())
        .isEqualTo(200);
  }

  @Test
  @DisplayName("登録のない名前、利用を止めた人、パスワードの誤りは同じ答え、止めている名前だけ別の文。残りの時間は示さない（SD35）")
  void refusesWithTwoTextsOnly() {
    String stopped = "s1-stop-" + UUID.randomUUID().toString().substring(0, 8);
    String wrong = "s1-miss-" + UUID.randomUUID().toString().substring(0, 8);
    String unknown = "s1-none-" + UUID.randomUUID().toString().substring(0, 8);
    String suspended = "s1-lock-" + UUID.randomUUID().toString().substring(0, 8);
    String stoppedPassword = registerStaff(stopped);
    registerStaff(wrong);
    registerStaff(suspended);
    staffAccess.disableStaff(stopped);
    for (int i = 0; i < 5; i++) {
      newClient().login(suspended, TestPasswords.random(16));
    }

    HttpResponse<String> byStopped = newClient().login(stopped, stoppedPassword);
    HttpResponse<String> byWrong = newClient().login(wrong, TestPasswords.random(16));
    HttpResponse<String> byUnknown = newClient().login(unknown, TestPasswords.random(16));
    HttpResponse<String> bySuspended = newClient().login(suspended, TestPasswords.random(16));

    String expected = withoutCsrf(byWrong.body()).replace(wrong, "NAME");
    assertThat(withoutCsrf(byStopped.body()).replace(stopped, "NAME")).isEqualTo(expected);
    assertThat(withoutCsrf(byUnknown.body()).replace(unknown, "NAME")).isEqualTo(expected);
    assertThat(byWrong.statusCode()).isEqualTo(200);
    assertThat(byWrong.body()).contains(REJECTED_TEXT).doesNotContain(SUSPENDED_TEXT);
    assertThat(bySuspended.statusCode()).isEqualTo(200);
    assertThat(bySuspended.body())
        .contains(SUSPENDED_TEXT, "data-testid=\"login-suspended\"")
        .doesNotContain(REJECTED_TEXT, "15 分", "分後");
  }

  private void holdPhoto(EntryClient client) {
    String csrf = at(TEN, () -> client.csrf("/staff/bouquets?add"));
    at(
        TEN,
        () ->
            client.postBytes(
                "/staff/bouquets/photos", TestPhotos.jpeg(64, 48), "X-XSRF-TOKEN", csrf));
  }

  private EntryClient loggedInAt(OffsetDateTime when) {
    String loginName = "expiry-" + UUID.randomUUID();
    String password = registerStaff(loginName);
    EntryClient client = newClient();
    at(when, () -> client.login(loginName, password));
    assertThat(client.cookies).containsKey(SESSION_COOKIE);
    return client;
  }

  private static String withoutCsrf(String page) {
    return page.replaceAll("name=\"_csrf\"[^>]*value=\"[^\"]+\"", "");
  }

  private static boolean clearsSessionCookie(HttpResponse<String> answer) {
    return answer.headers().allValues("Set-Cookie").stream()
        .anyMatch(
            cookie -> cookie.startsWith(SESSION_COOKIE + "=") && cookie.contains("Max-Age=0"));
  }
}
