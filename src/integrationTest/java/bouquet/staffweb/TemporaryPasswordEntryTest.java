package bouquet.staffweb;

import static bouquet.testing.WebClient.locationOf;
import static org.assertj.core.api.Assertions.assertThat;

import bouquet.testing.Staff;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import bouquet.testing.WebClient;
import java.time.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u1")
@DisplayName("仮のパスワードで入った人の入口（AC2.2.3、AC2.3.5、BR3.4 から BR3.7、NFR3.2）")
class TemporaryPasswordEntryTest {
  private final TestClock clock = new TestClock("2026-04-06T00:20:00Z");
  private TestApp app;
  private WebClient browser;
  private String temporary;

  @BeforeEach
  void start() {
    app = TestApp.web(TestDatabase.migrated().app(), clock, "bouquet.business-date=2026-04-01");
    temporary = Staff.createSato(app);
    browser = new WebClient(app.port());
  }

  @AfterEach
  void stop() {
    app.close();
  }

  @Test
  @DisplayName("新しいパスワードを決めるまで、ほかの画面へ進めず、決めると開こうとした画面へ進む")
  void decidesPasswordFirst() {
    browser.get("/login");
    var next = "/basic-info/suppliers";
    var login = browser.post("/login", "staffId", Staff.SATO, "password", temporary, "next", next);
    assertThat(locationOf(login)).isEqualTo("/password?next=%2Fbasic-info%2Fsuppliers");
    assertThat(locationOf(browser.get("/basic-info/items"))).startsWith("/password");

    var page = browser.get(locationOf(login));
    assertThat(locationOf(browser.post("/basic-info/suppliers/new", "name", "x")))
        .startsWith("/password");
    assertThat(page.body())
        .contains(
            "仮のパスワードは、出してから 24時間で使えなくなります。",
            "仮のパスワードとは違うものにしてください。",
            "確認用の日付で動いています: 今日は 4月1日（水）です。");
    assertThat(decide(Staff.PASSWORD, "違う入力").body()).contains("2つの入力が違います。");
    assertThat(decide("短い", "短い").body()).contains("12文字以上 64文字までで入れてください。");
    assertThat(decide(temporary, temporary).body())
        .contains("field-error")
        .doesNotContain(temporary);

    var before = browser.cookie("bouquet_pure_staff");
    assertThat(locationOf(decide(Staff.PASSWORD, Staff.PASSWORD))).isEqualTo(next);
    assertThat(browser.cookie("bouquet_pure_staff")).isNotEqualTo(before);
    assertThat(browser.get(next).statusCode()).isEqualTo(200);
    assertThat(locationOf(browser.get("/password"))).isEqualTo("/basic-info/products");
    assertThat(locationOf(browser.post("/password", "newPassword", "x")))
        .isEqualTo("/basic-info/products");
  }

  @Test
  @DisplayName("決めないまま 24 時間たつと、理由を示してログインの画面に戻る")
  void endsExpiredTemporaryPassword() {
    clock.advance(Duration.ofHours(23));
    browser.logIn(Staff.SATO, temporary);
    clock.advance(Duration.ofHours(1));

    var response = browser.get("/password");

    assertThat(browser.get(locationOf(response)).body())
        .contains("仮のパスワードは、出してから 24時間を過ぎたため使えません。管理者に連絡してください。");
    assertThat(browser.logIn(Staff.SATO, temporary).body()).contains("24時間を過ぎたため使えません");
  }

  @Test
  @DisplayName("決める前でも、ログアウトはできる")
  void logsOutBeforeDeciding() {
    browser.logIn(Staff.SATO, temporary);
    browser.get("/password");

    assertThat(locationOf(browser.post("/logout"))).isEqualTo("/login");
  }

  private java.net.http.HttpResponse<String> decide(String password, String again) {
    return browser.post(
        "/password",
        "newPassword",
        password,
        "newPasswordAgain",
        again,
        "next",
        "/basic-info/suppliers");
  }
}
