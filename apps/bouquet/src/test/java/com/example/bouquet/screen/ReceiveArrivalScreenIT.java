package com.example.bouquet.screen;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.RunningApp;
import com.example.bouquet.bootstrap.StaffSeed;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Response;
import com.microsoft.playwright.Route;
import com.microsoft.playwright.options.SelectOption;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** 昨日 8 本と入力した在庫と、昨日 15 本、今日 20 本、2 日後 30 本の予定がある花材で試す。 */
@Tag("u2")
@DisplayName("S4 入荷の窓")
class ReceiveArrivalScreenIT {

  private static final String ROSE = "バラ（赤）";
  private static final String NOT_ENTERED = "チューリップ";
  private static final String RECEIVE = "**/staff/stock/arrivals/receive";
  private static final String SAVE_FIRST = "保存すると押せます";
  private static final String SAVE_STOCK_FIRST = "現在の在庫を保存するか、入力を元に戻すと押せます";
  private static final DateTimeFormatter SHORT_DATE = DateTimeFormatter.ofPattern("M/d");

  @TempDir Path varDir;

  private RunningApp app;
  private String password;
  private final LocalDate today = LocalDate.now(ZoneId.of("Asia/Tokyo"));
  private final List<String> received = new ArrayList<>();

  @BeforeEach
  void startApp() {
    password = StaffSeed.register(varDir, "hanako", "架空 花子");
    StaffSeed.registerMaterialWithStock(varDir, ROSE, Map.of(-1, "15", 0, "20", 2, "30"));
    StaffSeed.registerMaterialWithAwaitingArrival(varDir, NOT_ENTERED, "1");
    app = RunningApp.start(varDir, RunningApp.freePort());
  }

  @AfterEach
  void stopApp() {
    if (app != null) {
      app.close();
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("窓の初めの値は、予定の日か今日と、予定の本数。やめるか Esc なら、何も送らずに閉じ、押したボタンに戻る（AC4.3.1、NFR9.4）")
  void opensWindowWithPlannedValues(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = openStock(browsers);
      Locator window = page.getByTestId("receipt");

      receiveButton(page, 0).click();
      assertThat(window).isVisible();
      assertThat(window.locator("h2")).hasText(ROSE + " を在庫に移す");
      assertThat(Browsers.focused(page)).isEqualTo("receipt-arrived-on");
      assertThat(page.getByTestId("receipt-arrived-on")).hasValue(today.minusDays(1).toString());
      assertThat(page.getByTestId("receipt-quantity")).hasValue("15");
      assertUsable(page);
      page.keyboard().press("Escape");
      assertThat(window).isHidden();
      assertFocusedRow(page, 0);

      // 予定が明日以降なら、初めの値は今日
      receiveButton(page, 2).click();
      assertThat(page.getByTestId("receipt-arrived-on")).hasValue(today.toString());
      assertThat(page.getByTestId("receipt-quantity")).hasValue("30");
      page.getByTestId("receipt-cancel").click();
      assertThat(window).isHidden();
      assertFocusedRow(page, 2);

      assertThat(received).isEmpty();
      assertThat(page.getByTestId("arrival-row")).hasCount(3);
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("尋ねるかどうかは、入荷日と本数を直すたびに決め直す。選ばずに押すと、送らずに知らせる。消えた質問の答えは送らない（BR11.3、BR11.5）")
  void decidesWhetherToAsk(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = openStock(browsers);
      Locator question = page.getByTestId("receipt-question");
      Locator arrivedOn = page.getByTestId("receipt-arrived-on");
      Locator quantity = page.getByTestId("receipt-quantity");
      String yesterday = today.minusDays(1).toString();

      receiveButton(page, 1).click();
      assertThat(question).isHidden();
      arrivedOn.fill(yesterday);
      assertThat(question)
          .containsText(SHORT_DATE.format(today.minusDays(1)) + " に在庫を入力したときに、この花材をもう数えましたか");
      quantity.fill("0");
      assertThat(question).isHidden();
      quantity.fill("5");
      assertThat(question).isVisible();
      assertThat(page.getByTestId("receipt-counted")).not().isChecked();
      assertThat(page.getByTestId("receipt-not-counted")).not().isChecked();

      page.getByTestId("receipt-submit").click();
      assertThat(page.getByTestId("receipt-choice-missing")).hasText("どちらかを選んでください");
      assertThat(Browsers.focused(page)).isEqualTo("receipt-not-counted");
      assertThat(received).isEmpty();
      assertUsable(page);

      page.getByTestId("receipt-counted").check();
      assertThat(page.getByTestId("receipt-choice-missing")).isEmpty();
      arrivedOn.fill(today.toString());
      assertThat(question).isHidden();
      page.getByTestId("receipt-submit").click();
      assertThat(page.getByTestId("notice-success")).hasText("5 本を在庫に移しました");
      assertThat(received).singleElement().asString().doesNotContain("alreadyCounted");
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("キーボードだけで移せる。窓は閉じ、知らせに操作の場所が移り、ほかの行の入力は残って、次の保存も通る（BR13.2、NFR9.4、NFR9.5）")
  void movesArrivalWithKeyboard(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = openStock(browsers);
      page.getByTestId("arrival-quantity").nth(1).fill("31");
      receiveButton(page, 0).focus();
      page.keyboard().press("Enter");
      assertThat(page.getByTestId("receipt")).isVisible();
      page.getByTestId("receipt-not-counted").focus();
      page.keyboard().press("Space");
      for (int step = 0; step < 2; step++) {
        page.keyboard().press("Tab");
      }
      assertThat(Browsers.focused(page)).isEqualTo("receipt-cancel");
      page.keyboard().press("Tab");
      assertThat(Browsers.focused(page)).isEqualTo("receipt-arrived-on");
      page.getByTestId("receipt-quantity").focus();
      page.keyboard().press("Enter");

      assertThat(page.getByTestId("notice-success")).hasText("15 本を在庫に移しました");
      assertThat(Browsers.focused(page)).isEqualTo("notice-success");
      assertThat(page.getByTestId("receipt")).isHidden();
      assertThat(page.getByTestId("lot-quantity")).hasValue("23");
      assertThat(page.getByTestId("arrival-row")).hasCount(2);
      assertThat(page.getByTestId("arrival-quantity").nth(1)).hasValue("31");
      assertUsable(page);

      page.getByTestId("arrivals-save").click();
      assertThat(page.getByTestId("notice-success")).hasText("入荷予定を保存しました");
      receiveButton(page, 1).click();
      assertThat(page.getByTestId("receipt-quantity")).hasValue("31");
      page.getByTestId("receipt-quantity").fill("0");
      page.getByTestId("receipt-submit").click();
      assertThat(page.getByTestId("notice-success")).hasText("予定だけを消しました");
      assertThat(page.getByTestId("lot-quantity")).hasValue("23");
      assertThat(page.getByTestId("arrival-row")).hasCount(1);
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("新しい行、直している行、在庫に保存前の入力があるとき、在庫が未入力のときは押せず、理由を読み上げる。元に戻せば押せる（BR11.6、BR13.4、NFR9.5）")
  void explainsWhyButtonIsBlocked(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = openStock(browsers);
      assertReasons(page, "", "", "");

      page.getByTestId("arrival-add").click();
      assertReasons(page, "", "", "", SAVE_FIRST);
      page.getByTestId("arrival-quantity").nth(0).fill("21");
      assertReasons(page, "", SAVE_FIRST, "", SAVE_FIRST);
      assertUsable(page);
      page.getByTestId("lot-quantity").fill("9");
      assertReasons(page, SAVE_STOCK_FIRST, SAVE_FIRST, SAVE_STOCK_FIRST, SAVE_FIRST);

      // 押せないときも操作の場所は置け、押しても何も起きない
      receiveButton(page, 0).focus();
      assertThat(Browsers.focused(page)).isEqualTo("arrival-receive");
      page.keyboard().press("Enter");
      receiveButton(page, 1).dispatchEvent("click");
      assertThat(page.getByTestId("receipt")).isHidden();

      page.getByTestId("lot-quantity").fill("8");
      page.getByTestId("arrival-quantity").nth(0).fill("20");
      page.getByTestId("arrival-remove").nth(3).click();
      assertReasons(page, "", "", "");
      page.getByTestId("lot-add").click();
      assertReasons(page, SAVE_STOCK_FIRST, SAVE_STOCK_FIRST, SAVE_STOCK_FIRST);
      page.getByTestId("stock-reset").click();
      assertReasons(page, "", "", "");

      page.getByTestId("stock-material").selectOption(new SelectOption().setLabel(NOT_ENTERED));
      assertReasons(page, "先に、現在の在庫を入力してください");
      assertUsable(page);
      assertThat(received).isEmpty();
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("誤り、質問、故障で返ったら、窓を開き直す。操作の場所は窓の中にあり、Esc で閉じると押したボタンに戻る（RD16、NFR9.3、NFR9.4）")
  void reopensWindow(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = openStock(browsers);
      Locator window = page.getByTestId("receipt");
      page.getByTestId("arrival-quantity").nth(1).fill("31");

      receiveButton(page, 1).click();
      page.getByTestId("receipt-quantity").fill("-1");
      Response refused =
          page.waitForResponse(RECEIVE, () -> page.getByTestId("receipt-submit").click());
      assertThat(window.getByTestId("error-list")).containsText("1 か所を直してください");
      assertThat(Browsers.focused(page)).isEqualTo("error-list");
      assertUsable(page);
      window.getByTestId("error-list").locator("a").click();
      assertThat(Browsers.focused(page)).isEqualTo("receipt-quantity");
      assertThat(page.getByTestId("receipt-quantity")).hasValue("-1");
      page.keyboard().press("Escape");
      assertThat(window).isHidden();
      assertFocusedRow(page, 1);
      assertThat(page.getByTestId("arrival-quantity").nth(1)).hasValue("31");

      // ほかの行を開くと、前の誤りは残っていない。画面の日付が古いと、アプリのほうが尋ねる
      receiveButton(page, 0).click();
      assertThat(window.getByTestId("error-list")).hasCount(0);
      assertThat(window.locator("[aria-invalid]")).hasCount(0);
      window.evaluate("window => { window.dataset.countedOn = '2000-01-01'; }");
      page.getByTestId("receipt-quantity").fill("14");
      assertThat(page.getByTestId("receipt-question")).isHidden();
      page.getByTestId("receipt-submit").click();
      assertThat(page.getByTestId("receipt-question")).isVisible();
      assertThat(Browsers.focused(page)).isEqualTo("receipt-not-counted");
      assertThat(page.getByTestId("receipt-quantity")).hasValue("14");
      assertUsable(page);
      page.keyboard().press("Escape");
      assertThat(window).isHidden();
      assertFocusedRow(page, 0);

      // 故障の画面は、誤りの画面の知らせだけを替えて作る
      String faulty =
          refused.text().replace("data-testid=\"error-list\"", "data-testid=\"save-problem\"");
      page.route(
          RECEIVE,
          route ->
              route.fulfill(
                  new Route.FulfillOptions()
                      .setStatus(500)
                      .setContentType("text/html; charset=UTF-8")
                      .setBody(faulty)));
      receiveButton(page, 1).click();
      page.getByTestId("receipt-submit").click();
      assertThat(window.getByTestId("save-problem")).isVisible();
      assertThat(Browsers.focused(page)).isEqualTo("save-problem");
      assertUsable(page);
      page.keyboard().press("Escape");
      assertFocusedRow(page, 1);
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("答えが届かなければ、窓の中で、予定が残っているか確かめるように示す。もう一度押しても足すのは 1 回だけ（BR11.7、NFR3.7）")
  void explainsLostAnswer(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = openStock(browsers);
      receiveButton(page, 1).click();

      // アプリは移したのに、答えだけが届かない
      List<Route> held = new ArrayList<>();
      page.route(RECEIVE, held::add);
      page.waitForRequest(RECEIVE, () -> page.getByTestId("receipt-submit").click());
      // 答えを待っている間は、Esc で閉じない
      page.keyboard().press("Escape");
      assertThat(page.getByTestId("receipt")).isVisible();
      page.waitForCondition(() -> !held.isEmpty());
      held.getFirst().fetch();
      held.getFirst().abort();
      assertThat(page.getByTestId("receipt-unknown"))
          .containsText("結果を確かめられませんでした。画面を開き直して、予定が残っているか確かめてください");
      assertThat(Browsers.focused(page)).isEqualTo("receipt-unknown");
      assertThat(page.getByTestId("receipt-quantity")).hasValue("20");
      assertThat(page.getByTestId("receipt-submit")).hasText("在庫に移す");
      assertUsable(page);
      page.unroute(RECEIVE);

      page.getByTestId("receipt-submit").click();
      assertThat(page.getByTestId("receipt")).isHidden();
      assertThat(page.getByTestId("save-problem")).containsText("もう在庫に移されたか、消されています");
      assertThat(Browsers.focused(page)).isEqualTo("save-problem");
      assertThat(page.getByTestId("lot-quantity").nth(0)).hasValue("8");
      assertThat(page.getByTestId("lot-quantity").nth(1)).hasValue("20");
      assertThat(page.getByTestId("arrival-row")).hasCount(2);
      assertUsable(page);
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("2 つの画面で同じ予定を移すと、後のほうは足さず、保存前の入力を残す。保存し直しても、移した予定はよみがえらない（BR11.7、BR12.3、NFR4.5）")
  void doesNotReviveMovedArrival(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      Page first = openStock(browsers);
      Page second = openStock(browsers);
      second.getByTestId("arrival-quantity").nth(1).fill("31");
      for (Page page : List.of(first, second)) {
        receiveButton(page, 1).click();
        page.getByTestId("receipt-submit").click();
        assertThat(page.getByTestId("receipt")).isHidden();
      }

      assertThat(second.getByTestId("save-problem")).containsText("もう在庫に移されたか、消されています");
      assertThat(second.getByTestId("arrival-conflict")).isVisible();
      assertThat(second.getByTestId("arrival-gone")).containsText("この行は保存しません");
      assertThat(second.getByTestId("arrival-quantity")).hasValue("31");
      assertReasons(second, SAVE_FIRST, SAVE_FIRST);
      assertUsable(second);
      second.getByTestId("arrivals-save").click();
      assertThat(second.getByTestId("notice-success")).hasText("入荷予定を保存しました");
      assertThat(second.getByTestId("arrival-row")).hasCount(2);
      assertThat(second.getByTestId("lot-quantity")).hasCount(2);
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("JavaScript が動かないときは、「入荷した」を出さない（LC7）")
  void hidesButtonWithoutScripts(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = browsers.newPageWithoutScripts(1280);
      logIn(page);
      page.navigate(app.url("/staff/stock"));

      assertThat(page.getByTestId("arrival-row")).hasCount(3);
      assertThat(receiveButton(page, 0)).isHidden();
      assertThat(page.getByTestId("receipt")).isHidden();
    }
  }

  private Page openStock(Browsers browsers) {
    Page page = browsers.newPage(1280);
    page.onRequest(request -> {
      if (request.url().endsWith("/arrivals/receive")) {
        received.add(request.postData());
      }
    });
    logIn(page);
    page.navigate(app.url("/staff/stock"));
    assertThat(page.getByTestId("arrival-row")).hasCount(3);
    return page;
  }

  private void logIn(Page page) {
    page.navigate(app.url("/staff/login"));
    page.getByTestId("login-name").fill("hanako");
    page.getByTestId("login-password").fill(password);
    page.getByTestId("login-submit").click();
    page.waitForURL(app.url("/staff/orders"));
  }

  private static Locator receiveButton(Page page, int row) {
    return page.getByTestId("arrival-row").nth(row).getByTestId("arrival-receive");
  }

  /** 「入荷した」のある行ごとに、押せない理由を確かめる。押せる行では空。 */
  private static void assertReasons(Page page, String... reasons) {
    Locator buttons = page.getByTestId("arrival-receive");
    assertThat(buttons).hasCount(reasons.length);
    for (int index = 0; index < reasons.length; index++) {
      Locator button = buttons.nth(index);
      if (reasons[index].isEmpty()) {
        assertThat(button).not().hasAttribute("aria-disabled", "true");
        assertThat(button).hasAccessibleDescription("");
      } else {
        assertThat(button).hasAttribute("aria-disabled", "true");
        assertThat(button).hasAccessibleDescription(reasons[index]);
        assertThat(page.getByText(reasons[index]).first()).isVisible();
      }
    }
  }

  private static void assertFocusedRow(Page page, int row) {
    assertThat(Browsers.focused(page)).isEqualTo("arrival-receive");
    assertThat(receiveButton(page, row)).isFocused();
  }

  private static void assertUsable(Page page) {
    for (int width : new int[] {768, 1280}) {
      page.setViewportSize(width, 800);
      Browsers.assertNoSidewaysScroll(page);
      Browsers.assertAccessible(page);
    }
  }
}
