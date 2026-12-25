package com.example.bouquet.screen;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.RunningApp;
import com.example.bouquet.bootstrap.StaffSeed;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Route;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.SelectOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@Tag("u4")
@DisplayName("C2 と C3 の動き（BR25.2、RD37、NFR9.13 から NFR9.15、NFR10.6、NFR10.7）")
class EntryFlowScreenIT {

  private static final String PLACE = "**/order/place";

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
  @DisplayName("C3 の 2 つのフォームは 1 つのまとまりで、どちらを送っても 2 つのボタンが押せなくなり、押したボタンの文だけが変わる。「戻る」で戻ると、押せる状態に戻る")
  void sendsOneFormAtATime(String channel) {
    start();
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = open(browsers);
      goToConfirmation(page);
      Locator place = page.getByTestId("order-place");
      Locator edit = page.getByTestId("order-edit");

      // 確定の答えを止めておき、送っている間の様子を見る
      page.route(PLACE, route -> {});
      page.getByTestId("order-place").scrollIntoViewIfNeeded();
      place.click();
      assertThat(place).hasText("送信しています…");
      assertThat(place).isDisabled();
      assertThat(edit).isDisabled();
      assertThat(edit).hasText("入力に戻って直す");
      page.unrouteAll();
      // 送った結果の画面は開き直せないので、C1 から進み直す
      page.navigate(app.url("/"));
      goToConfirmation(page);

      // 戻る操作は、横取りしないふつうの送信。答えを止め、移る前のページの中で、送っている間の様子と、
      // ページを残すブラウザーで戻ったときの pageshow のあとの様子を読む。
      // C3 は保存させない（no-store）ので、Playwright の「戻る」ではページが作り直される
      page.route("**/order/edit", route -> {});
      Object states =
          page.evaluate(
              """
              async () => {
                const edit = document.querySelector('[data-testid=order-edit]');
                const place = document.querySelector('[data-testid=order-place]');
                const state = () => [edit.textContent, edit.disabled, place.disabled].join(' ');
                edit.click();
                await new Promise((resolve) => setTimeout(resolve, 50));
                const sending = state();
                window.dispatchEvent(new PageTransitionEvent('pageshow', { persisted: true }));
                return [sending, state()];
              }
              """);
      assertThat(states).isEqualTo(List.of("入力の画面を開いています… true true", "入力に戻って直す false false"));
      page.unrouteAll();
      page.navigate(app.url("/"));
      goToConfirmation(page);
      page.getByTestId("order-edit").click();
      assertThat(page.locator("h1")).hasText("注文の内容を入力する");
      assertThat(page.getByTestId("recipient-name")).hasValue("届け先の目印");
      assertThat(problems).isEmpty();
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName(
      "断りの C3 は理由の文に、届け日を選び直す C2 は届け日の欄に、操作の場所が 1 つだけ移る。どの状態も axe の違反がなく、幅 375 で横に動かさずに見られる")
  void movesFocusToAnswer(String channel) {
    start();
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = open(browsers);
      page.getByTestId("bouquet-order").first().click();
      // 8 つの欄すべてに誤りがある状態
      page.getByTestId("message").fill("あ".repeat(201));
      page.getByTestId("customer-email").fill("mihon");
      page.getByTestId("order-confirm").click();
      assertThat(page.getByTestId("error-list")).containsText("8 か所を直してください");
      assertThat(Browsers.focused(page)).isEqualTo("error-list");
      assertUsable(page);

      page.getByTestId("message").fill("");
      page.getByTestId("customer-email").fill("");
      fillOrder(page);
      // 区切りのない 200 文字も、横に動かさずに見られる
      page.getByTestId("recipient-address").fill("a".repeat(200));
      page.getByTestId("order-confirm").click();
      assertThat(page.locator("h1")).hasText("内容を確認する");
      assertUsable(page);

      // 確認したときと花束の価格が違う、という答えにする
      page.evaluate(
          "document.querySelector('form[data-replaces-screen] [name=price]').value = '1'");
      page.getByTestId("order-place").click();
      assertThat(page.getByTestId("order-refusal")).containsText("確認している間に、花束の内容が変わりました");
      assertThat(page.getByTestId("order-changes")).containsText("価格：1 円 から ");
      assertThat(Browsers.focused(page)).isEqualTo("order-refusal");
      assertUsable(page);

      // 選んだ届け日が過ぎた、という答えにする
      page.evaluate(
          "document.querySelector('form[data-replaces-screen] [name=deliveryDate]').value = '2000-01-01'");
      page.getByTestId("order-place").click();
      assertThat(page.getByTestId("order-refusal")).containsText("届け日を選び直してください");
      assertThat(page.getByTestId("order-place")).hasCount(0);
      assertThat(page.getByTestId("order-edit")).hasCount(0);
      assertThat(Browsers.focused(page)).isEqualTo("order-refusal");
      assertUsable(page);

      page.getByTestId("order-choose-date").click();
      assertThat(page.locator("h1")).hasText("注文の内容を入力する");
      assertThat(Browsers.focused(page)).isEqualTo("delivery-date");
      assertThat(page.locator("[data-focus-on-load]")).hasCount(1);
      assertThat(page.getByTestId("delivery-date")).hasAttribute("aria-invalid", "true");
      assertThat(page.getByTestId("delivery-date"))
          .hasAttribute("aria-describedby", "deliveryDate-hint deliveryDate-error");
      assertUsable(page);
      assertThat(problems).isEmpty();
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("JavaScript を止めても、誤りの表示、確認、戻る操作、確定を終えられる")
  void worksWithoutScripts(String channel) {
    start();
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = browsers.newPageWithoutScripts(375);
      page.navigate(app.url("/"));
      page.getByTestId("bouquet-order").first().click();
      page.getByTestId("order-confirm").click();
      assertThat(page.getByTestId("error-list")).containsText("6 か所を直してください");

      fillOrder(page);
      page.getByTestId("order-confirm").click();
      assertThat(page.locator("h1")).hasText("内容を確認する");
      page.getByTestId("order-edit").click();
      assertThat(page.locator("h1")).hasText("注文の内容を入力する");
      assertThat(page.getByTestId("recipient-name")).hasValue("届け先の目印");
      page.getByTestId("order-confirm").click();
      page.getByTestId("order-place").click();
      assertThat(page.locator("h1")).hasText("ご注文を受け付けました");
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("キーボードだけで、誤りの一覧から欄へ進み、欄を直して離れ、確認し、戻る操作で戻り、届け日を選び直して確定できる（NFR9.14）")
  void finishesWithKeyboardOnly(String channel) {
    start();
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = open(browsers);
      tabTo(page, "bouquet-order");
      page.keyboard().press("Enter");
      assertThat(page.locator("h1")).hasText("注文の内容を入力する");

      tabTo(page, "order-confirm");
      page.keyboard().press("Enter");
      assertThat(Browsers.focused(page)).isEqualTo("error-list");
      page.keyboard().press("Tab");
      assertThat(page.evaluate("document.activeElement.getAttribute('href')"))
          .isEqualTo("#deliveryDate");
      page.keyboard().press("Enter");
      assertThat(Browsers.focused(page)).isEqualTo("delivery-date");
      page.keyboard().press("ArrowDown");
      for (List<String> field :
          List.of(
              List.of("recipient-name", "届け先の目印"),
              List.of("recipient-address", "架空県見本市見本町 1-2-3"),
              List.of("recipient-phone", "000-0000-0000"),
              List.of("message", ""),
              List.of("customer-name", "注文者の目印"),
              List.of("customer-phone", "000-0000-0001"))) {
        page.keyboard().press("Tab");
        assertThat(Browsers.focused(page)).isEqualTo(field.getFirst());
        page.keyboard().type(field.getLast());
      }
      page.keyboard().press("Tab");
      // 直して離れた欄の誤りは消え、一覧もなくなる
      assertThat(page.getByTestId("error-list")).hasCount(0);
      tabTo(page, "order-confirm");
      page.keyboard().press("Enter");
      assertThat(page.locator("h1")).hasText("内容を確認する");

      // 戻る操作
      tabTo(page, "order-edit");
      page.keyboard().press("Enter");
      assertThat(page.locator("h1")).hasText("注文の内容を入力する");
      assertThat(page.getByTestId("recipient-name")).hasValue("届け先の目印");
      tabTo(page, "order-confirm");
      page.keyboard().press("Enter");
      assertThat(page.locator("h1")).hasText("内容を確認する");

      // 選んだ届け日が過ぎた、という答えにする（試験の準備で、得意先の操作ではない）
      page.evaluate(
          "document.querySelector('form[data-replaces-screen] [name=deliveryDate]').value = '2000-01-01'");
      tabTo(page, "order-place");
      page.keyboard().press("Enter");
      assertThat(page.getByTestId("order-refusal")).containsText("届け日を選び直してください");
      assertThat(Browsers.focused(page)).isEqualTo("order-refusal");
      tabTo(page, "order-choose-date");
      page.keyboard().press("Enter");
      assertThat(page.locator("h1")).hasText("注文の内容を入力する");
      assertThat(Browsers.focused(page)).isEqualTo("delivery-date");
      page.keyboard().press("ArrowDown");
      page.keyboard().press("Tab");
      assertThat(page.getByTestId("error-list")).hasCount(0);
      tabTo(page, "order-confirm");
      page.keyboard().press("Enter");
      assertThat(page.locator("h1")).hasText("内容を確認する");
      tabTo(page, "order-place");
      page.keyboard().press("Enter");
      assertThat(page.getByTestId("order-number"))
          .hasText(java.util.regex.Pattern.compile("A-\\d{4}"));
      assertThat(problems).isEmpty();
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("JavaScript を止めても、届け日が過ぎたと断られたあと、届け日を選び直して確定できる（NFR10.7）")
  void choosesDateAgainWithoutScripts(String channel) {
    start();
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = browsers.newPageWithoutScripts(375);
      page.navigate(app.url("/"));
      goToConfirmation(page);

      // 送る確定の届け日だけを、過ぎた日に書き換える（試験の準備で、得意先の操作ではない）
      page.route(
          PLACE,
          route ->
              route.resume(
                  new Route.ResumeOptions()
                      .setPostData(
                          route
                              .request()
                              .postData()
                              .replaceFirst("deliveryDate=[^&]*", "deliveryDate=2000-01-01"))));
      page.getByTestId("order-place").click();
      assertThat(page.getByTestId("order-refusal")).containsText("届け日を選び直してください");
      page.unrouteAll();

      page.getByTestId("order-choose-date").click();
      assertThat(page.locator("h1")).hasText("注文の内容を入力する");
      assertThat(page.locator("#deliveryDate-error")).hasText("誤り：届け日を選び直してください");
      assertThat(page.getByTestId("recipient-name")).hasValue("届け先の目印");
      page.getByTestId("delivery-date").selectOption(new SelectOption().setIndex(1));
      page.getByTestId("order-confirm").click();
      assertThat(page.locator("h1")).hasText("内容を確認する");
      page.getByTestId("order-place").click();
      assertThat(page.locator("h1")).hasText("ご注文を受け付けました");
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("確定の答えが入力の誤りで、画面を入れ替えて示した C2 でも、欄を離れたときの消し込みと、送る前の確かめが動く（BR28.1、BR28.2）")
  void checksReplacedEntry(String channel) {
    start();
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = open(browsers);
      goToConfirmation(page);
      // 届け先の名前を空にした確定にする（試験の準備で、得意先の操作ではない）
      page.evaluate(
          "document.querySelector('form[data-replaces-screen] [name=recipientName]').value = ''");
      page.getByTestId("order-place").click();
      assertThat(page.locator("h1")).hasText("注文の内容を入力する");
      assertThat(page.getByTestId("error-list")).containsText("1 か所を直してください");

      page.getByTestId("recipient-name").fill("届け先の目印");
      page.keyboard().press("Tab");
      assertThat(page.locator("#recipientName-error")).hasCount(0);
      assertThat(page.getByTestId("error-list")).hasCount(0);

      AtomicInteger sent = new AtomicInteger();
      page.onRequest(request -> {
        if (request.url().endsWith("/order/confirm")) {
          sent.incrementAndGet();
        }
      });
      page.getByTestId("customer-name").fill("");
      page.getByTestId("order-confirm").click();
      assertThat(page.getByTestId("error-list")).containsText("1 か所を直してください");
      assertThat(Browsers.focused(page)).isEqualTo("error-list");
      assertThat(sent.get()).isZero();
      assertThat(problems).isEmpty();
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName(
      "通しの流れ：誤りを直して確認し、戻って届け日を直し、スタッフが価格を直したあとの確定で新しい内容を確かめ、もう一度押して受注ができ、S2 に出る（AC2.3、AC2.4）")
  void ordersThroughWholeFlow(String channel) {
    StaffSeed.insertSampleData(varDir);
    String password = StaffSeed.register(varDir, "hanako", "架空 花子");
    app = RunningApp.start(varDir, RunningApp.freePort());
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = open(browsers);
      page.getByTestId("bouquet-card")
          .filter(new Locator.FilterOptions().setHasText("春のバラの花束"))
          .getByTestId("bouquet-order")
          .click();
      page.getByTestId("order-confirm").click();
      assertThat(page.getByTestId("error-list")).isVisible();
      fillOrder(page);
      page.getByTestId("order-confirm").click();
      assertThat(page.locator("h1")).hasText("内容を確認する");

      page.getByTestId("order-edit").click();
      assertThat(page.locator("h1")).hasText("注文の内容を入力する");
      page.getByTestId("delivery-date").selectOption(new SelectOption().setIndex(2));
      page.getByTestId("order-confirm").click();
      assertThat(page.locator("h1")).hasText("内容を確認する");

      Page staff = browsers.newPage(1280);
      staff.navigate(app.url("/staff/login"));
      staff.getByTestId("login-name").fill("hanako");
      staff.getByTestId("login-password").fill(password);
      staff.getByTestId("login-submit").click();
      staff.waitForURL(app.url("/staff/orders"));
      staff.navigate(app.url("/staff/bouquets"));
      staff
          .getByRole(AriaRole.ROW)
          .filter(new Locator.FilterOptions().setHasText("春のバラの花束"))
          .getByTestId("bouquet-edit")
          .click();
      staff.getByTestId("bouquet-price").fill("6000");
      staff.getByTestId("bouquet-save").click();
      assertThat(staff.getByTestId("notice-success")).hasText("保存しました");

      page.getByTestId("order-place").click();
      assertThat(page.getByTestId("order-changes")).containsText("価格：5,500 円 から 6,000 円");
      assertThat(page.getByTestId("order-contents")).containsText("6,000 円（税込）");
      page.getByTestId("order-place").click();
      Locator number = page.getByTestId("order-number");
      assertThat(number).hasText(java.util.regex.Pattern.compile("A-\\d{4}"));

      staff.navigate(app.url("/staff/orders"));
      assertThat(
              staff
                  .getByTestId("order-row")
                  .filter(new Locator.FilterOptions().setHasText(number.textContent())))
          .containsText("春のバラの花束");
      assertThat(problems).isEmpty();
    }
  }

  private void start() {
    StaffSeed.insertSampleData(varDir);
    app = RunningApp.start(varDir, RunningApp.freePort());
  }

  private Page open(Browsers browsers) {
    Page page = browsers.newPage(1280);
    page.onConsoleMessage(message -> {
      // 断りの答え（409）は、ブラウザーが読み込みの失敗として書くが、決めた答えである
      if (message.type().equals("error") && !message.text().contains("status of 409")) {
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
    page.getByTestId("recipient-address").fill("架空県見本市見本町 1-2-3");
    page.getByTestId("recipient-phone").fill("000-0000-0000");
    page.getByTestId("customer-name").fill("注文者の目印");
    page.getByTestId("customer-phone").fill("000-0000-0001");
  }

  /** 決めた部品に着くまで Tab を押す。 */
  private static void tabTo(Page page, String testId) {
    for (int i = 0; i < 40 && !Browsers.focused(page).equals(testId); i++) {
      page.keyboard().press("Tab");
    }
    assertThat(Browsers.focused(page)).isEqualTo(testId);
  }

  private static void assertUsable(Page page) {
    for (int width : new int[] {1280, 375}) {
      page.setViewportSize(width, 800);
      Browsers.assertNoSidewaysScroll(page);
      Browsers.assertAccessible(page);
    }
    page.setViewportSize(1280, 800);
  }
}
