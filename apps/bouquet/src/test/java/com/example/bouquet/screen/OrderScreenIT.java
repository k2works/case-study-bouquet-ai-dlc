package com.example.bouquet.screen;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.RunningApp;
import com.example.bouquet.bootstrap.StaffSeed;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Route;
import com.microsoft.playwright.assertions.LocatorAssertions;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.SelectOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@Tag("u1")
@DisplayName("C1 から C4 の画面")
class OrderScreenIT {

  /** 架空のデータの受注の続きの番号。 */
  private static final String FIRST_NUMBER = "A-%04d".formatted(StaffSeed.SAMPLE_ORDERS + 1);

  private static final String SECOND_NUMBER = "A-%04d".formatted(StaffSeed.SAMPLE_ORDERS + 2);

  private static final String PLACE = "**/order/place";
  private static final String UNKNOWN = "結果を確かめられませんでした。もう一度「この内容で注文する」を押してください。注文が重なることはありません";

  @TempDir Path varDir;

  private RunningApp app;
  private final List<String> problems = new ArrayList<>();

  @AfterEach
  void stopApp() {
    if (app != null) {
      app.close();
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("ログインなしで、花束を選んでから受注番号を受け取るまで進める。どの画面も axe の違反がなく、決めた幅で使える")
  void ordersWithoutLogin(String channel) {
    startWithSampleData();
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = open(browsers);

      assertThat(page.getByTestId("bouquet-card")).hasCount(2);
      assertUsable(page, "花束を選ぶ");
      page.getByTestId("bouquet-order").first().click();
      assertUsable(page, "注文の内容を入力する");

      page.getByTestId("order-confirm").click();
      assertThat(page.getByTestId("error-list").getByRole(AriaRole.LINK)).hasCount(6);
      assertThat(Browsers.focused(page)).isEqualTo("error-list");
      assertUsable(page, "注文の内容を入力する");
      page.getByTestId("error-list").getByRole(AriaRole.LINK).nth(1).click();
      assertThat(Browsers.focused(page)).isEqualTo("recipient-name");

      fillOrder(page);
      page.getByTestId("order-confirm").click();
      assertThat(page.getByTestId("order-contents")).containsText("届け先の目印");
      assertUsable(page, "内容を確認する");

      page.getByTestId("order-place").click();
      assertThat(page.getByTestId("order-number")).hasText(FIRST_NUMBER);
      assertThat(page.getByTestId("order-contents")).containsText("000-0000-0000");
      assertThat(page).hasTitle("ご注文を受け付けました｜フレール・メモワール");
      assertThat(page.evaluate("document.activeElement === document.querySelector('h1')"))
          .isEqualTo(true);
      assertUsable(page, "ご注文を受け付けました");
      assertThat(page.url()).doesNotContain(FIRST_NUMBER, "?");

      // 見た目と動きが、安全の設定（CSP）で止められていない
      assertThat(problems).isEmpty();
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("10 秒で答えがなければ、待つのをやめて押し直せる。受け付けられていても、押し直しと、戻って押したときは、同じ受注番号になる")
  void keepsOneOrderWhenAnswerIsLost(String channel) {
    startWithSampleData();
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = open(browsers);
      goToConfirmation(page);
      Locator place = page.getByTestId("order-place");

      // つながらないときと、注文の画面でない故障の答えが届いたとき
      List<Consumer<Route>> failures =
          List.of(
              Route::abort,
              route ->
                  route.fulfill(
                      new Route.FulfillOptions()
                          .setStatus(500)
                          .setContentType("text/html")
                          .setBody("<main><h1>表示できませんでした</h1></main>")));
      for (Consumer<Route> failure : failures) {
        page.route(PLACE, failure);
        place.click();
        assertThat(page.getByTestId("order-unknown")).hasText(UNKNOWN);
        assertThat(page.getByTestId("order-unknown")).isVisible();
        assertThat(place).isEnabled();
        page.unroute(PLACE);
      }

      // アプリは受け付けたのに、答えが届かないとき
      page.route(PLACE, Route::fetch);
      place.click();
      assertThat(place).hasText("送信しています…");
      assertThat(place).isDisabled();
      assertThat(page.getByTestId("order-status")).hasText("送信しています…");
      assertThat(page.getByTestId("order-unknown")).isHidden();
      assertThat(page.getByTestId("order-unknown"))
          .isVisible(new LocatorAssertions.IsVisibleOptions().setTimeout(12_000));
      assertThat(Browsers.focused(page)).isEqualTo("order-unknown");
      assertThat(page.locator("main")).not().containsText("注文は完了していません");
      assertThat(place).hasText("この内容で注文する");
      Browsers.assertAccessible(page);
      page.unroute(PLACE);

      place.click();
      assertThat(page.getByTestId("order-number")).hasText(FIRST_NUMBER);

      page.goBack();
      assertThat(page.locator("h1")).hasText("内容を確認する");
      assertThat(page).hasTitle("注文の内容の確認｜フレール・メモワール");
      assertThat(page.getByTestId("order-unknown")).isHidden();
      place.click();
      assertThat(page.getByTestId("order-number")).hasText(FIRST_NUMBER);
      assertThat(page.getByTestId("order-differs")).hasCount(0);

      page.getByTestId("back-to-bouquets").click();
      goToConfirmation(page);
      place.click();
      assertThat(page.getByTestId("order-number")).hasText(SECOND_NUMBER);
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("キーボードだけで注文できる")
  void ordersWithKeyboardOnly(String channel) {
    startWithSampleData();
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = open(browsers);
      page.keyboard().press("Tab");
      page.keyboard().press("Enter");
      assertThat(page.locator("h1")).hasText("注文の内容を入力する");

      tabTo(page, "delivery-date");
      page.keyboard().press("ArrowDown");
      // U4 から、電話番号とメールアドレスの形を確かめる（BR23.2、BR23.3）
      for (List<String> field :
          List.of(
              List.of("recipient-name", "000"),
              List.of("recipient-address", "000"),
              List.of("recipient-phone", "000-0000-0000"),
              List.of("message", "000"),
              List.of("customer-name", "000"),
              List.of("customer-phone", "000-0000-0001"),
              List.of("customer-email", "mihon@example.com"))) {
        page.keyboard().press("Tab");
        assertThat(Browsers.focused(page)).isEqualTo(field.getFirst());
        page.keyboard().type(field.getLast());
      }
      page.keyboard().press("Enter");
      assertThat(page.locator("h1")).hasText("内容を確認する");

      tabTo(page, "order-place");
      page.keyboard().press("Enter");
      assertThat(page.getByTestId("order-number")).hasText(FIRST_NUMBER);
      assertThat(problems).isEmpty();
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("完了の画面のアドレスを、ほかのブラウザーで開いても、同じブラウザーで開き直しても、注文は見えない（NFR8.2）")
  void hidesOrderFromOthers(String channel) {
    startWithSampleData();
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = open(browsers);
      goToConfirmation(page);
      page.getByTestId("order-place").click();
      assertThat(page.getByTestId("order-number")).hasText(FIRST_NUMBER);

      Page other = browsers.newPage(375);
      other.navigate(page.url());
      page.reload();

      for (Page opened : List.of(other, page)) {
        assertThat(opened.locator("h1")).hasText("花束を選ぶ");
        assertThat(opened.content()).doesNotContain(FIRST_NUMBER, "目印");
      }
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("注文できる花束がなければ、そのことを示す")
  void explainsNoBouquets(String channel) {
    app = RunningApp.start(varDir, RunningApp.freePort());
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = open(browsers);

      assertThat(page.getByTestId("no-bouquets")).hasText("いま注文できる花束はありません");
      assertUsable(page, "花束を選ぶ");
    }
  }

  private void startWithSampleData() {
    StaffSeed.insertSampleData(varDir);
    app = RunningApp.start(varDir, RunningApp.freePort());
  }

  private Page open(Browsers browsers) {
    Page page = browsers.newPage(375);
    page.onConsoleMessage(message -> {
      if (message.type().equals("error")) {
        problems.add(message.text());
      }
    });
    page.navigate(app.url("/"));
    return page;
  }

  private static void goToConfirmation(Page page) {
    page.getByTestId("bouquet-order").first().click();
    fillOrder(page);
    page.getByTestId("order-confirm").click();
    assertThat(page.locator("h1")).hasText("内容を確認する");
  }

  private static void fillOrder(Page page) {
    page.getByTestId("delivery-date").selectOption(new SelectOption().setIndex(1));
    page.getByTestId("recipient-name").fill("届け先の目印");
    page.getByTestId("recipient-address").fill("架空県見本市見本町 1-2-3\n見本ビル 4 階");
    page.getByTestId("recipient-phone").fill("000-0000-0000");
    page.getByTestId("message").fill("おめでとう\nございます");
    page.getByTestId("customer-name").fill("注文者の目印");
    page.getByTestId("customer-phone").fill("000-0000-0001");
  }

  /** 決めた部品に着くまで Tab を押す。 */
  private static void tabTo(Page page, String testId) {
    for (int i = 0; i < 5 && !Browsers.focused(page).equals(testId); i++) {
      page.keyboard().press("Tab");
    }
    assertThat(Browsers.focused(page)).isEqualTo(testId);
  }

  private static void assertUsable(Page page, String heading) {
    assertThat(page.locator("h1")).hasText(heading);
    for (int width : new int[] {1280, 900, 375}) {
      page.setViewportSize(width, 800);
      Browsers.assertNoSidewaysScroll(page);
      Browsers.assertAccessible(page);
    }
  }
}
