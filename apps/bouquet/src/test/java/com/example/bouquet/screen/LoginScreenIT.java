package com.example.bouquet.screen;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.RunningApp;
import com.example.bouquet.TestPasswords;
import com.example.bouquet.bootstrap.StaffSeed;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Response;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@Tag("u1")
@DisplayName("S1 ログインの画面")
class LoginScreenIT {

  private static final String STAFF_NAME = "架空 <b>花子</b>";

  @TempDir static Path varDir;

  private static String password;
  private static RunningApp app;

  @BeforeAll
  static void startApp() {
    password = StaffSeed.register(varDir, "hanako", STAFF_NAME);
    app = RunningApp.start(varDir, RunningApp.freePort());
  }

  @AfterAll
  static void stopApp() {
    app.close();
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("キーボードだけで、ログインしてからログアウトまでできる")
  void worksWithKeyboardOnly(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = browsers.newPage(1280);
      page.navigate(app.url("/staff/login"));

      page.keyboard().press("Tab");
      assertThat(Browsers.focused(page)).isEqualTo("login-name");
      assertFocusIsVisible(page);
      page.keyboard().type("hanako");
      page.keyboard().press("Tab");
      assertThat(Browsers.focused(page)).isEqualTo("login-password");
      page.keyboard().type(password);
      page.keyboard().press("Tab");
      assertThat(Browsers.focused(page)).isEqualTo("login-submit");
      page.keyboard().press("Enter");

      page.waitForURL(app.url("/staff/orders"));
      assertThat(page).hasTitle("受注一覧｜フレール・メモワール スタッフ用");
      assertThat(tabStops(page, 7))
          .containsExactly(
              "skip-link",
              "menu-orders",
              "menu-projection",
              "menu-materials",
              "menu-bouquets",
              "logout",
              // U8 で、見出しのすぐあとに「電話の注文を入力する」を置いた（BR38.1）
              "phone-order-new");
      page.getByTestId("logout").focus();
      page.keyboard().press("Enter");

      page.waitForURL(app.url("/staff/login"));
      assertThat(page).hasTitle("ログイン｜フレール・メモワール スタッフ用");
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("合わなければ、理由を先頭に示してそこへ移る。ログイン名は残り、パスワードは残らない")
  void showsRejection(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = browsers.newPage(1280);
      page.navigate(app.url("/staff/login"));
      fillAndSubmit(page, "<i>taro</i>", TestPasswords.random(12));

      assertThat(page.getByTestId("login-problem")).hasText("ログイン名かパスワードが違います");
      assertThat(Browsers.focused(page)).isEqualTo("login-problem");
      assertThat(page.getByTestId("login-name")).hasValue("<i>taro</i>");
      assertThat(page.getByTestId("login-password")).hasValue("");
      Browsers.assertAccessible(page);
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("送っている間は、ボタンの文を変えて押せなくする")
  void disablesButtonWhileSending(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = browsers.newPage(1280);
      page.navigate(app.url("/staff/login"));

      // Playwright は画面が移るまで待つので、押した直後のボタンを、ブラウザーの中で読む
      Object button =
          page.getByTestId("login-submit")
              .evaluate("b => { b.click(); return b.disabled + ' ' + b.textContent; }");

      assertThat(button).isEqualTo("true ログインしています…");
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("ログインの前後と誤りの画面は、axe の違反がなく、幅 1,280 と 375 で横に動かさずに使える")
  void isAccessibleAtEveryWidth(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = browsers.newPage(1280);
      List<String> problems = new ArrayList<>();
      page.onConsoleMessage(message -> {
        if (message.type().equals("error") && !message.text().contains("404")) {
          problems.add(message.text());
        }
      });
      page.navigate(app.url("/staff/login"));
      assertUsable(page, "ログイン");
      assertThat(page.getByTestId("login-form").boundingBox().width).isEqualTo(420);

      fillAndSubmit(page, "hanako", password);
      page.waitForURL(app.url("/staff/orders"));
      assertUsable(page, "受注一覧");
      assertThat(page.getByTestId("menu-orders")).hasAttribute("aria-current", "page");
      // 書式の記号も、文字のまま示す（NFR7.2）
      assertThat(page.getByTestId("staff-name")).hasText(STAFF_NAME);

      for (String address : List.of("/staff/nothing", "/error")) {
        Response response = page.navigate(app.url(address));
        assertThat(response.status()).isEqualTo(404);
        assertUsable(page, "表示できませんでした");
      }
      // 見た目と動きが、安全の設定（CSP）で止められていない
      assertThat(problems).isEmpty();
    }
  }

  private static void assertUsable(Page page, String heading) {
    assertThat(page.locator("h1")).hasText(heading);
    for (int width : new int[] {375, 1280}) {
      page.setViewportSize(width, 800);
      Browsers.assertNoSidewaysScroll(page);
      Browsers.assertAccessible(page);
    }
  }

  private static void fillAndSubmit(Page page, String loginName, String value) {
    page.getByTestId("login-name").fill(loginName);
    page.getByTestId("login-password").fill(value);
    page.getByTestId("login-submit").click();
  }

  private static void assertFocusIsVisible(Page page) {
    assertThat(
            page.evaluate(
                "(() => { const s = getComputedStyle(document.activeElement);"
                    + " return s.outlineWidth + ' ' + s.outlineStyle + ' ' + s.outlineColor; })()"))
        .isEqualTo("3px solid rgb(11, 87, 208)");
  }

  /** 画面の先頭から Tab を押したときに、操作の場所が進む順。 */
  private static List<String> tabStops(Page page, int count) {
    List<String> stops = new ArrayList<>();
    for (int i = 0; i < count; i++) {
      page.keyboard().press("Tab");
      stops.add(Browsers.focused(page));
    }
    return stops;
  }
}
