package com.example.bouquet.screen;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.RunningApp;
import com.example.bouquet.bootstrap.StaffSeed;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Route;
import com.microsoft.playwright.assertions.LocatorAssertions;
import com.microsoft.playwright.options.SelectOption;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@Tag("u2")
@DisplayName("S4 在庫と入荷予定の画面")
class ArrivalPlanScreenIT {

  private static final String ROSE = "バラ（赤）";
  private static final String TULIP = "チューリップ";
  private static final String SAVE = "**/staff/stock/arrivals";
  private static final DateTimeFormatter SHORT_DATE = DateTimeFormatter.ofPattern("M/d");

  @TempDir Path varDir;

  private RunningApp app;
  private String password;
  private final LocalDate today = LocalDate.now(ZoneId.of("Asia/Tokyo"));

  /** 1 つめの花材には、昨日入荷するはずだった 15 本の予定がある。2 つめには何もない。 */
  @BeforeEach
  void startApp() {
    password = StaffSeed.register(varDir, "hanako", "架空 花子");
    StaffSeed.registerMaterialWithAwaitingArrival(varDir, ROSE, "15");
    StaffSeed.registerMaterialWithAwaitingArrival(varDir, TULIP, "1");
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
  @DisplayName("入荷予定の行を足し、直し、除いて保存できる。在庫の入力は残る。予定なし、確認待ち、誤りのどれも axe の違反がない（AC4.2.1、NFR9.3）")
  void savesArrivalsKeepingStockInput(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      List<String> problems = new ArrayList<>();
      Page page = openStock(browsers, problems);
      assertThat(page.getByTestId("arrival-awaiting"))
          .hasText(SHORT_DATE.format(today.minusDays(1)) + " 15 本 入荷の確認待ち");
      assertThat(page.getByTestId("arrivals-none")).isHidden();
      assertUsable(page);

      page.getByTestId("lot-quantity").fill("77");
      page.getByTestId("arrival-remove").click();
      assertThat(Browsers.focused(page)).isEqualTo("arrival-add");
      assertThat(page.getByTestId("arrivals-none")).isVisible();
      assertUsable(page);

      page.getByTestId("arrival-add").click();
      assertThat(Browsers.focused(page)).isEqualTo("arrival-expected-on");
      assertThat(page.getByTestId("arrivals-none")).isHidden();
      page.getByTestId("arrivals-save").click();
      assertThat(page.getByTestId("error-list")).containsText("2 か所を直してください");
      assertThat(Browsers.focused(page)).isEqualTo("error-list");
      assertUsable(page);
      page.getByTestId("error-list").locator("a").nth(1).click();
      assertThat(Browsers.focused(page)).isEqualTo("arrival-quantity");

      fillArrival(page, 0, 2, "30");
      page.getByTestId("arrival-add").click();
      fillArrival(page, 1, 2, "5");
      page.getByTestId("arrivals-save").click();
      assertThat(page.getByTestId("notice-success")).hasText("入荷予定を保存しました");
      assertThat(Browsers.focused(page)).isEqualTo("notice-success");
      assertThat(page.getByTestId("arrival-quantity").nth(0)).hasValue("30");
      assertThat(page.getByTestId("arrival-quantity").nth(1)).hasValue("5");
      assertThat(page.getByTestId("lot-quantity")).hasValue("77");

      // 足した行で誤ったあとも、在庫の枠を保存しても、入荷予定の入力は残る
      page.getByTestId("arrival-quantity").nth(1).fill("目印");
      page.getByTestId("lot-arrived-on").fill(today.toString());
      page.getByTestId("stock-save").click();
      assertThat(page.getByTestId("notice-success")).hasText("現在の在庫を保存しました");
      assertThat(page.getByTestId("arrival-quantity").nth(1)).hasValue("目印");
      page.getByTestId("arrivals-reset").click();
      assertThat(page.getByTestId("arrival-quantity").nth(1)).hasValue("5");
      assertUsable(page);
      assertThat(problems).isEmpty();
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("2 つの画面で直すと、後の保存は先の変更を知らせ、自分の入力で保存し直すか、今の内容を読み込める（AC4.2.4、NFR4.5）")
  void letsStaffChooseAfterConflict(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      Page first = openStock(browsers, new ArrayList<>());
      Page second = openStock(browsers, new ArrayList<>());
      first.getByTestId("arrival-add").click();
      fillArrival(first, 0, 1, "8");
      second.getByTestId("arrival-remove").click();
      second.getByTestId("arrival-add").click();
      fillArrival(second, 0, 3, "28");
      second.getByTestId("arrivals-save").click();
      assertThat(second.getByTestId("notice-success")).isVisible();

      first.getByTestId("arrivals-save").click();

      assertThat(first.getByTestId("arrival-conflict")).containsText("保存していません");
      assertThat(Browsers.focused(first)).isEqualTo("arrival-conflict");
      assertThat(first.getByTestId("arrival-current"))
          .hasText(SHORT_DATE.format(today.plusDays(3)) + " 28 本");
      assertThat(first.getByTestId("arrival-gone")).containsText("この行は保存しません");
      assertThat(first.getByTestId("arrival-quantity")).hasValue("8");
      assertUsable(first);

      // 読み込むと、今の内容になる。同じように直して、自分の入力で保存し直す
      first.getByTestId("arrivals-reset").click();
      assertThat(first.getByTestId("arrival-conflict")).hasCount(0);
      assertThat(first.getByTestId("arrival-quantity")).hasValue("28");
      second.getByTestId("arrival-quantity").fill("29");
      second.getByTestId("arrivals-save").click();
      assertThat(second.getByTestId("notice-success")).isVisible();
      first.getByTestId("arrival-quantity").fill("9");
      first.getByTestId("arrivals-save").click();
      assertThat(first.getByTestId("arrival-conflict")).isVisible();
      assertThat(first.getByTestId("arrivals-save")).hasText("自分の入力で保存し直す");
      first.getByTestId("arrivals-save").click();
      assertThat(first.getByTestId("notice-success")).hasText("入荷予定を保存しました");
      second.reload();
      assertThat(second.getByTestId("arrival-quantity")).hasValue("9");
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("保存していない入力があれば、花材の切り替え、リンク、ログアウトの前に確かめる。残れば入力が残り、移れば移る（BR13.3）")
  void confirmsBeforeLeaving(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      List<String> problems = new ArrayList<>();
      Page page = openStock(browsers, problems);
      Locator dialog = page.getByTestId("dialog");
      Locator material = page.getByTestId("stock-material");
      page.getByTestId("lot-quantity").fill("77");

      for (String control : List.of("go-to-projection", "menu-orders", "logout")) {
        page.getByTestId(control).click();
        assertThat(dialog).containsText("保存していない入力があります");
        assertThat(Browsers.focused(page)).isEqualTo("dialog-back");
        page.getByTestId("dialog-back").click();
        assertThat(dialog).isHidden();
        assertThat(page.getByTestId(control)).isEnabled();
        assertThat(Browsers.focused(page)).isEqualTo(control);
      }
      material.selectOption(new SelectOption().setLabel(TULIP));
      assertThat(dialog).isVisible();
      assertUsable(page);
      page.keyboard().press("Escape");
      assertThat(dialog).isHidden();
      assertThat(material.locator("option:checked")).hasText(ROSE);
      assertThat(page.getByTestId("lot-quantity")).hasValue("77");

      material.selectOption(new SelectOption().setLabel(TULIP));
      page.getByTestId("dialog-proceed").click();
      assertThat(material.locator("option:checked")).hasText(TULIP);
      assertThat(page.getByTestId("lot-quantity")).hasValue("");
      page.getByTestId("arrival-add").click();
      page.getByTestId("go-to-projection").click();
      page.getByTestId("dialog-proceed").click();
      assertThat(page.locator("h1")).hasText("在庫推移");
      assertThat(problems).isEmpty();
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("元の値に戻すか、保存すれば、確かめずに移る。画面を閉じるときは、ブラウザーの確認を出す（BR13.3）")
  void asksOnlyWhenInputIsUnsaved(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = openStock(browsers, new ArrayList<>());
      List<String> dialogs = new ArrayList<>();
      page.onDialog(dialog -> {
        dialogs.add(dialog.type());
        dialog.accept();
      });

      page.getByTestId("lot-quantity").fill("77");
      page.reload();
      assertThat(dialogs).containsExactly("beforeunload");

      page.getByTestId("lot-quantity").fill("77");
      page.getByTestId("lot-quantity").fill("");
      page.getByTestId("arrival-add").click();
      page.getByTestId("arrival-remove").nth(1).click();
      page.getByTestId("go-to-projection").click();
      assertThat(page.locator("h1")).hasText("在庫推移");
      page.getByTestId("projection-stock").click();

      page.getByTestId("lot-remove").click();
      page.getByTestId("stock-save").click();
      assertThat(page.getByTestId("notice-success")).isVisible();
      page.getByTestId("go-to-projection").click();
      assertThat(page.locator("h1")).hasText("在庫推移");
      assertThat(dialogs).hasSize(1);
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("キーボードだけで入荷予定を足して保存できる。Enter は、その欄の枠だけを保存する（NFR9.4）")
  void savesPaneWithEnter(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = openStock(browsers, new ArrayList<>());
      page.getByTestId("arrival-add").focus();
      page.keyboard().press("Enter");
      assertThat(Browsers.focused(page)).isEqualTo("arrival-expected-on");
      page.getByTestId("arrival-expected-on").fill(today.plusDays(1).toString());
      page.getByTestId("arrival-quantity").focus();
      page.keyboard().type("12");
      page.keyboard().press("Enter");
      assertThat(page.getByTestId("notice-success")).hasText("入荷予定を保存しました");
      assertThat(page.getByTestId("stock-not-entered")).isVisible();

      page.getByTestId("lot-arrived-on").fill(today.toString());
      page.getByTestId("lot-quantity").focus();
      page.keyboard().type("20");
      page.keyboard().press("Enter");
      assertThat(page.getByTestId("notice-success")).hasText("現在の在庫を保存しました");
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("JavaScript が動かなくても、ボタンで両方の枠を保存できる。Enter では何も送らない（RD12）")
  void worksWithoutScripts(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = browsers.newPageWithoutScripts(1280);
      logIn(page);
      page.navigate(app.url("/staff/stock"));
      page.getByTestId("lot-arrived-on").fill(today.toString());
      page.getByTestId("lot-quantity").fill("20");
      List<String> sent = new ArrayList<>();
      page.onRequest(request -> sent.add(request.method() + " " + request.url()));
      page.getByTestId("lot-quantity").press("Enter");

      page.getByTestId("arrivals-save").click();
      assertThat(page.getByTestId("notice-success")).hasText("入荷予定を保存しました");
      assertThat(page.getByTestId("lot-quantity")).hasValue("20");
      page.getByTestId("stock-save").click();
      assertThat(page.getByTestId("notice-success")).hasText("現在の在庫を保存しました");
      assertThat(sent.stream().filter(request -> request.startsWith("POST")))
          .containsExactly(
              "POST " + app.url("/staff/stock/arrivals"), "POST " + app.url("/staff/stock"));
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("答えが届かないか、断られたら、入力を残して知らせる。待つのは 10 秒まで。送っている間は、どちらの枠も操作できない（NFR11.6）")
  void keepsInputWhenAnswerIsLost(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = openStock(browsers, new ArrayList<>());
      Locator save = page.getByTestId("arrivals-save");
      Locator unknown = page.getByTestId("stock-unknown");
      page.getByTestId("lot-quantity").fill("77");
      page.getByTestId("arrival-add").click();
      fillArrival(page, 0, 1, "8");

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
        page.route(SAVE, failure);
        save.click();
        assertThat(unknown).containsText("結果を確かめられませんでした");
        assertThat(save).isEnabled();
        page.unroute(SAVE);
      }

      // アプリは保存したのに、答えが届かないとき
      page.route(SAVE, Route::fetch);
      save.click();
      assertThat(page.getByTestId("stock-status")).hasText("保存しています…");
      assertThat(page.getByTestId("stock-pane")).hasAttribute("inert", "");
      assertThat(page.getByTestId("arrivals-pane")).hasAttribute("inert", "");
      assertThat(unknown).isHidden();
      assertThat(unknown).isVisible(new LocatorAssertions.IsVisibleOptions().setTimeout(12_000));
      assertThat(Browsers.focused(page)).isEqualTo("stock-unknown");
      assertThat(page.locator("[inert]")).hasCount(0);
      assertThat(page.getByTestId("lot-quantity")).hasValue("77");
      assertThat(page.getByTestId("arrival-quantity")).hasValue("8");
      assertUsable(page);
      page.unroute(SAVE);

      // 確かめの値が合わず、断られたとき。理由を示し、入力は残す
      page.locator("input[name=_csrf]").last().evaluate("field => field.value = 'x'");
      save.click();
      assertThat(page.getByTestId("stock-refused")).not().isEmpty();
      assertThat(page.getByTestId("stock-refused")).isVisible();
      assertThat(Browsers.focused(page)).isEqualTo("stock-refused");
      assertThat(unknown).isHidden();
      assertThat(page.getByTestId("arrival-quantity")).hasValue("8");

      // ログインが切れたとき。ログインの画面に移る
      page.context().clearCookies();
      save.click();
      page.waitForURL(url -> url.contains("/staff/login"));
      assertThat(page.getByTestId("login-submit")).isVisible();
    }
  }

  private Page openStock(Browsers browsers, List<String> problems) {
    Page page = browsers.newPage(1280);
    page.onConsoleMessage(message -> {
      if (message.type().equals("error")) {
        problems.add(message.text());
      }
    });
    logIn(page);
    page.navigate(app.url("/staff/stock"));
    assertThat(page.locator("h1")).hasText("在庫と入荷予定を入力する");
    return page;
  }

  private void logIn(Page page) {
    page.navigate(app.url("/staff/login"));
    page.getByTestId("login-name").fill("hanako");
    page.getByTestId("login-password").fill(password);
    page.getByTestId("login-submit").click();
    page.waitForURL(app.url("/staff/orders"));
  }

  private void fillArrival(Page page, int row, int daysLater, String quantity) {
    page.getByTestId("arrival-expected-on").nth(row).fill(today.plusDays(daysLater).toString());
    page.getByTestId("arrival-quantity").nth(row).fill(quantity);
  }

  private static void assertUsable(Page page) {
    for (int width : new int[] {768, 1280}) {
      page.setViewportSize(width, 800);
      Browsers.assertNoSidewaysScroll(page);
      Browsers.assertAccessible(page);
    }
  }
}
