package com.example.bouquet.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.TestPhotos;
import com.example.bouquet.staffaccess.application.ExpiryCheck;
import com.example.bouquet.staffui.BreakablePendingPhotos;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@Tag("u7")
@DisplayName("入り口の 30 分の時間切れと残りの時間")
class SessionGateTest extends EntryTestApp {

  private static final String LOGIN = "/staff/login";
  private static final String EXPIRED = "/staff/login?reason=expired";
  private static final String ORDERS = "/staff/orders";
  private static final String SESSION = "/staff/session";
  private static final String SESSION_COOKIE = "bouquet-staff";
  private static final String REMAINING = "Bouquet-Session-Remaining";
  private static final OffsetDateTime TEN = OffsetDateTime.parse("2026-12-19T10:00:00+09:00");

  @Autowired BreakablePendingPhotos pendingPhotos;

  @Test
  @DisplayName("ログイン中の答えには、30 分のミリ秒の残りの時間が付き、画面をまるごと返すときは head にも入る（SD38）")
  void tellsRemainingTime() {
    EntryClient client = loggedInAt(TEN);

    HttpResponse<String> screen = at(TEN.plusMinutes(5), () -> client.get(ORDERS));
    HttpResponse<String> check = at(TEN.plusMinutes(6), () -> client.get(SESSION));

    assertThat(screen.statusCode()).isEqualTo(200);
    assertThat(screen.headers().allValues(REMAINING)).containsExactly("1800000");
    assertThat(screen.body())
        .contains("<meta name=\"bouquet-session-remaining\" content=\"1800000\">");
    assertThat(check.statusCode()).isEqualTo(204);
    assertThat(check.headers().allValues(REMAINING)).containsExactly("1800000");
    assertThat(check.body()).isEmpty();
  }

  @Test
  @DisplayName("「続けて使う」の確かめは、最後に操作した日時を進める（BR34.3）")
  void continuingExtends() {
    EntryClient client = loggedInAt(TEN);

    at(TEN.plusMinutes(29), () -> client.get(SESSION));

    assertThat(staffAccess.checkExpiry(client.cookies.get(SESSION_COOKIE), TEN.plusMinutes(30)))
        .isEqualTo(new ExpiryCheck.Active(Duration.ofMinutes(29)));
  }

  @Test
  @DisplayName("30 分たった要求は、GET も POST も、理由を付けて S1 に移り、クッキーを消し、預かった写真を捨てる（BR34.2）")
  void movesExpiredToLoginWithReason() {
    for (String method : List.of("GET", "POST")) {
      EntryClient client = loggedInAt(TEN);
      String csrf = at(TEN, () -> client.csrf("/staff/bouquets?add"));
      at(
          TEN,
          () ->
              client.postBytes(
                  "/staff/bouquets/photos", TestPhotos.jpeg(64, 48), "X-XSRF-TOKEN", csrf));
      int held = pendingPhotos.count();

      HttpResponse<String> answer =
          at(
              TEN.plusMinutes(30),
              () ->
                  method.equals("GET")
                      ? client.get(ORDERS)
                      : client.post("/staff/materials", Map.of("_csrf", csrf, "name", "a")));

      assertThat(answer.statusCode()).as(method).isEqualTo(303);
      assertThat(location(answer)).as(method).isEqualTo(EXPIRED);
      assertThat(answer.headers().allValues(REMAINING)).as(method).isEmpty();
      assertThat(clearsSessionCookie(answer)).as(method).isTrue();
      assertThat(client.cookies).as(method).doesNotContainKey(SESSION_COOKIE);
      assertThat(pendingPhotos.count()).as(method).isEqualTo(held - 1);
    }
  }

  @Test
  @DisplayName("印のない要求には、クッキーを消す見出しを付けない（BR34.10）")
  void neverClearsWithoutCookie() {
    HttpResponse<String> answer = newClient().get(ORDERS);

    assertThat(location(answer)).isEqualTo(LOGIN);
    assertThat(clearsSessionCookie(answer)).isFalse();
  }

  @Test
  @DisplayName("利用を止めた人の要求は、理由なしの S1 に移り、クッキーを消す（BR35.1）")
  void movesStoppedStaffWithoutReason() {
    String loginName = "gate-stop-" + UUID.randomUUID();
    String password = registerStaff(loginName);
    EntryClient client = newClient();
    at(TEN, () -> client.login(loginName, password));
    // disableStaff は行も消すので、行が残ったまま利用を止めた状態（BR35.1）を、保存先で直接作る
    database
        .sql("UPDATE staff_account SET active = FALSE WHERE login_name = :name")
        .param("name", loginName)
        .update();

    HttpResponse<String> answer = at(TEN.plusMinutes(1), () -> client.get(ORDERS));

    assertThat(location(answer)).isEqualTo(LOGIN);
    assertThat(clearsSessionCookie(answer)).isTrue();
  }

  @Test
  @DisplayName("ログインしていない「続けて使う」の確かめは、S1 に移る")
  void continuingWithoutLoginMovesToLogin() {
    HttpResponse<String> answer = newClient().get(SESSION);

    assertThat(answer.statusCode()).isEqualTo(303);
    assertThat(location(answer)).isEqualTo(LOGIN);
  }

  @Test
  @DisplayName("確かめの値のないログアウトは断られ、ログイン中の状態が残る（NFR7.33）")
  void refusesLogoutWithoutCsrf() {
    EntryClient client = loggedInAt(TEN);

    HttpResponse<String> answer =
        at(TEN.plusMinutes(1), () -> client.post("/staff/logout", Map.of()));

    assertThat(answer.statusCode()).isEqualTo(403);
    assertThat(at(TEN.plusMinutes(2), () -> client.get(ORDERS)).statusCode()).isEqualTo(200);
  }

  private EntryClient loggedInAt(OffsetDateTime when) {
    String loginName = "gate-" + UUID.randomUUID();
    String password = registerStaff(loginName);
    EntryClient client = newClient();
    at(when, () -> client.login(loginName, password));
    assertThat(client.cookies).containsKey(SESSION_COOKIE);
    return client;
  }

  private static boolean clearsSessionCookie(HttpResponse<String> answer) {
    return answer.headers().allValues("Set-Cookie").stream()
        .anyMatch(
            cookie -> cookie.startsWith(SESSION_COOKIE + "=") && cookie.contains("Max-Age=0"));
  }
}
