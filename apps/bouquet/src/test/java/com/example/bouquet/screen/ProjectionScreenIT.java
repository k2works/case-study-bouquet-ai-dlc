package com.example.bouquet.screen;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.RunningApp;
import com.example.bouquet.bootstrap.StaffSeed;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.PlaywrightException;
import com.microsoft.playwright.Route;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.BoundingBox;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** S3 在庫推移の、期間、絞り込み、内訳の画面の動き（RD19、RD20）。 */
@Tag("u6")
@DisplayName("S3 在庫推移の切り替え、絞り込み、内訳")
class ProjectionScreenIT {

  private static final String PROJECTION = "/staff/projection";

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
  @DisplayName(
      "期間と絞り込みを選ぶと、表だけが入れ替わり、操作の場所は選んだ部品に残り、示している花材の数が読み上げの部品に入る。30 日間の表は、花材名の列が止まったまま矢印で動く（NFR9.6 から NFR9.8、NFR10.4）")
  @Tag("u3")
  void switchesPeriodAndFilter(String channel) {
    StaffSeed.insertSampleData(varDir);
    String password = StaffSeed.register(varDir, "hanako", "架空 花子");
    app = RunningApp.start(varDir, RunningApp.freePort());
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = openProjection(browsers, password);
      // 架空のデータの花材は 6 種類。U3 で足した、どこにも使わない花材を含む
      assertThat(page.getByTestId("projection-count")).hasText("6 種類を示しています");
      assertThat(page.getByTestId("projection-count")).hasAttribute("role", "status");
      assertThat(page.getByTestId("projection-show")).isHidden();
      assertState(page, "7 日間");
      assertThat(fitsWithoutScroll(page)).isTrue();
      markMain(page);

      page.getByTestId("projection-days-30").focus();
      page.keyboard().press("Space");
      assertThat(page.getByTestId("projection-date")).hasCount(30);
      assertThat(page).hasURL(app.url(PROJECTION + "?days=30"));
      assertThat(Browsers.focused(page)).isEqualTo("projection-days-30");
      assertThat(mainIsKept(page)).isTrue();
      assertThat(page.getByTestId("projection-result")).not().hasAttribute("aria-busy", "true");
      assertThat(page.getByTestId("projection-loading")).isHidden();
      assertState(page, "30 日間");
      assertPinnedWhileScrolling(page);

      page.getByTestId("projection-only").focus();
      page.keyboard().press("Space");
      // ユリ（白）は、30 日間なら廃棄がある。ガーベラは未入力なので外れ、数だけを知らせる
      assertThat(page.getByTestId("projection-row")).hasCount(4);
      assertThat(page.getByTestId("projection-count")).hasText("4 種類を示しています");
      assertThat(page.getByTestId("projection-unentered"))
          .hasText("ほかに、在庫が未入力で出庫予定のある花材が 1 種類あります");
      assertThat(page).hasURL(app.url(PROJECTION + "?days=30&only=problems"));
      assertThat(Browsers.focused(page)).isEqualTo("projection-only");
      assertState(page, "絞り込みで知らせあり");

      page.getByTestId("projection-days-7").check();
      assertThat(page.getByTestId("projection-row")).hasCount(3);
      assertThat(page.getByTestId("projection-count")).hasText("3 種類を示しています");
      assertThat(page).hasURL(app.url(PROJECTION + "?only=problems"));
      assertThat(mainIsKept(page)).isTrue();
      assertThat(problems).isEmpty();
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName(
      "花材名を押すと、表の下に内訳を示して見出しへ移り、別の花材で入れ替わり、もう一度押すと閉じて花材名に戻る。絞り込みで外れると閉じる。続けて選ぶと最後だけが残り、「戻る」は前の画面に、S4 から「戻る」と同じ選び方に戻る（BR17.2、BR17.3、NFR9.7）")
  void opensAndClosesBreakdown(String channel) {
    StaffSeed.insertSampleData(varDir);
    String password = StaffSeed.register(varDir, "hanako", "架空 花子");
    app = RunningApp.start(varDir, RunningApp.freePort());
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = openProjection(browsers, password);
      markMain(page);

      material(page, "バラ（赤）").focus();
      page.keyboard().press("Enter");
      assertThat(page.getByTestId("projection-detail-heading")).hasText("バラ（赤）の内訳");
      assertThat(Browsers.focused(page)).isEqualTo("projection-detail-heading");
      assertThat(material(page, "バラ（赤）")).hasAttribute("aria-expanded", "true");
      assertThat(page).hasURL(Pattern.compile("/staff/projection\\?material=[0-9a-z-]+$"));
      assertThat(page.getByTestId("projection-detail-day")).hasCount(7);
      assertState(page, "内訳");

      material(page, "ガーベラ").focus();
      page.keyboard().press("Enter");
      assertThat(page.getByTestId("projection-detail-heading")).hasText("ガーベラの内訳");
      assertThat(page.getByTestId("projection-detail")).containsText("計算できません");
      assertThat(page.getByTestId("projection-detail-heading")).hasCount(1);
      assertState(page, "未入力の花材の内訳");

      material(page, "ガーベラ").focus();
      page.keyboard().press("Enter");
      assertThat(page.getByTestId("projection-detail")).hasCount(0);
      assertThat(Browsers.focused(page)).isEqualTo("projection-material");
      assertThat(page.locator(":focus")).hasText("ガーベラ");
      assertThat(page).hasURL(app.url(PROJECTION));

      // ユリ（白）は 7 日間では不足も廃棄もないので、絞り込むと内訳を閉じる
      material(page, "ユリ（白）").click();
      assertThat(page.getByTestId("projection-detail-heading")).hasText("ユリ（白）の内訳");
      page.getByTestId("projection-only").check();
      assertThat(page.getByTestId("projection-row")).hasCount(3);
      assertThat(page.getByTestId("projection-detail")).hasCount(0);
      // 外れた花材の番号は、アドレスにも残さない（SD14）
      assertThat(page).hasURL(app.url(PROJECTION + "?only=problems"));

      // 続けて選ぶと、先に選んだものの答えは待たない
      List<Route> held = new ArrayList<>();
      page.route(url -> url.contains("days=30") && !url.contains("only"), held::add);
      page.getByTestId("projection-only").uncheck();
      page.getByTestId("projection-days-30").check();
      assertThat(page.getByTestId("projection-result")).hasAttribute("aria-busy", "true");
      page.unrouteAll();
      page.getByTestId("projection-only").check();
      assertThat(page.getByTestId("projection-row")).hasCount(4);
      assertThat(page).hasURL(app.url(PROJECTION + "?days=30&only=problems"));
      resumeAll(held);
      assertThat(page.getByTestId("projection-row")).hasCount(4);
      assertThat(page.getByTestId("projection-date")).hasCount(30);
      assertThat(mainIsKept(page)).isTrue();

      // S4 へ進んで「戻る」と、同じ選び方で開き直す
      page.getByTestId("projection-unconfirmed").first().click();
      assertThat(page.locator("h1")).hasText("在庫と入荷予定を入力する");
      page.goBack();
      assertThat(page).hasURL(app.url(PROJECTION + "?days=30&only=problems"));
      assertThat(page.getByTestId("projection-days-30")).isChecked();
      assertThat(page.getByTestId("projection-only")).isChecked();
      assertThat(page.getByTestId("projection-row")).hasCount(4);

      // 選んでも履歴は増えないので、「戻る」は受注一覧に戻る
      page.goBack();
      assertThat(page.locator("h1")).hasText("受注一覧");
      assertThat(problems).isEmpty();
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName(
      "10 秒で答えがないときと、つながらないときは、表を残して知らせ、部品とアドレスを今の表に戻す。故障なら本文をまるごと故障の画面に替え、ログインが切れていればログインの画面へ移る（RD19、OD5）")
  void handlesMissingAnswers(String channel) {
    StaffSeed.insertSampleData(varDir);
    String password = StaffSeed.register(varDir, "hanako", "架空 花子");
    app = RunningApp.start(varDir, RunningApp.freePort());
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = openProjection(browsers, password);
      page.clock().install();
      page.reload();
      String opened = page.url();

      List<Route> held = new ArrayList<>();
      page.route(url -> url.contains("days=30"), held::add);
      page.getByTestId("projection-days-30").click();
      assertThat(page.getByTestId("projection-result")).hasAttribute("aria-busy", "true");
      // 待っている間は、その場所に「読み込んでいます」と示し、表は隠さない（interaction-spec の読み込み中）
      assertThat(page.getByTestId("projection-loading")).isVisible();
      assertThat(page.getByTestId("projection-loading")).hasText("読み込んでいます");
      assertThat(page.getByTestId("projection-table")).isVisible();
      assertThat(page.getByTestId("projection-days-30")).isEnabled();
      page.clock().runFor(9_000);
      assertThat(page.getByTestId("projection-failed")).isHidden();
      page.clock().runFor(1_000);
      assertNoChange(page, opened);
      page.unrouteAll();
      resumeAll(held);

      page.route(url -> url.contains("only=problems"), Route::abort);
      page.getByTestId("projection-only").click();
      assertNoChange(page, opened);
      assertThat(page.getByTestId("projection-only")).not().isChecked();
      page.unrouteAll();

      page.route(
          url -> url.contains("days=30"),
          route ->
              route.fulfill(
                  new Route.FulfillOptions()
                      .setStatus(500)
                      .setContentType("text/html; charset=UTF-8")
                      .setBody(
                          "<!DOCTYPE html><html lang=\"ja\"><head><title>表示できませんでした</title></head>"
                              + "<body><main class=\"page stack\" data-testid=\"staff-error\">"
                              + "<h1>表示できませんでした</h1><p>問い合わせの番号：abcd1234</p></main></body></html>")));
      page.getByTestId("projection-days-30").check();
      assertThat(page.getByTestId("staff-error")).containsText("問い合わせの番号：abcd1234");
      assertThat(page.getByTestId("projection-table")).hasCount(0);
      assertThat(page.locator("main")).not().containsText("種類を示しています");
      assertThat(page).hasURL(app.url(PROJECTION + "?days=30"));
      page.unrouteAll();

      page.navigate(app.url(PROJECTION));
      page.context().clearCookies();
      page.getByTestId("projection-days-30").check();
      page.waitForURL(Pattern.compile("/staff/login"));
      assertThat(page.getByTestId("login-form")).isVisible();
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("不足も廃棄もないときは、その文と「絞り込みを解く」を示し、解くと表に戻って操作の場所が絞り込みの部品に移り、印が外れる（BR16.2、RD19）")
  void showsNoneLeft(String channel) {
    String password = StaffSeed.register(varDir, "hanako", "架空 花子");
    StaffSeed.registerMaterialWithAwaitingArrival(varDir, "シャクヤク", "10");
    app = RunningApp.start(varDir, RunningApp.freePort());
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = openProjection(browsers, password);

      page.getByTestId("projection-days-30").check();
      page.getByTestId("projection-only").check();
      assertThat(page.getByTestId("projection-none")).hasText("不足も廃棄もありません");
      assertThat(page.getByTestId("projection-count")).hasText("0 種類を示しています");
      assertThat(page.getByTestId("projection-table")).hasCount(0);
      assertState(page, "絞り込みで 0 件");

      page.getByTestId("projection-unfilter").focus();
      page.keyboard().press("Enter");
      assertThat(page.getByTestId("projection-row")).hasCount(1);
      assertThat(Browsers.focused(page)).isEqualTo("projection-only");
      assertThat(page.getByTestId("projection-only")).not().isChecked();
      assertThat(page.getByTestId("projection-days-30")).isChecked();
      assertThat(page).hasURL(app.url(PROJECTION + "?days=30"));
      assertThat(problems).isEmpty();
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("JavaScript が動かなくても、「表示する」と花材名で、同じ期間、絞り込み、内訳を開ける（NFR9.6、RD19）")
  void worksWithoutScripts(String channel) {
    StaffSeed.insertSampleData(varDir);
    String password = StaffSeed.register(varDir, "hanako", "架空 花子");
    app = RunningApp.start(varDir, RunningApp.freePort());
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = browsers.newPageWithoutScripts(1280);
      logIn(page, password);
      page.navigate(app.url(PROJECTION));

      page.getByTestId("projection-days-30").check();
      page.getByTestId("projection-only").check();
      page.getByTestId("projection-show").click();
      assertThat(page.getByTestId("projection-date")).hasCount(30);
      assertThat(page.getByTestId("projection-row")).hasCount(4);

      material(page, "ユリ（白）").click();
      assertThat(page.getByTestId("projection-detail-heading")).hasText("ユリ（白）の内訳");
      assertThat(page.getByTestId("projection-detail-day")).hasCount(30);
      assertThat(page.getByTestId("projection-only")).isChecked();

      material(page, "ユリ（白）").click();
      assertThat(page.getByTestId("projection-detail")).hasCount(0);
      assertThat(page.getByTestId("projection-date")).hasCount(30);
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @Tag("u2")
  @DisplayName("入荷の確認待ちを押して S4 へ進み、「入荷した」を押して在庫推移に戻ると、今日の見込みが届いた本数だけ増え、確認待ちが消える（W20、AC4.3.5）")
  void receivesFromProjection(String channel) {
    StaffSeed.insertSampleData(varDir);
    String password = StaffSeed.register(varDir, "hanako", "架空 花子");
    app = RunningApp.start(varDir, RunningApp.freePort());
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = openProjection(browsers, password);
      Locator tulip =
          page.getByTestId("projection-row")
              .filter(new Locator.FilterOptions().setHasText("チューリップ"));
      long before = firstFigure(tulip);
      assertThat(tulip.getByTestId("projection-unconfirmed")).hasCount(1);

      tulip.getByTestId("projection-unconfirmed").click();
      assertThat(page.getByTestId("stock-material").locator("option:checked")).hasText("チューリップ");
      page.getByTestId("arrival-receive").first().click();
      page.getByTestId("receipt-quantity").fill("15");
      page.getByTestId("receipt-not-counted").check();
      page.getByTestId("receipt-submit").click();
      assertThat(page.getByTestId("notice-success")).hasText("15 本を在庫に移しました");

      page.getByTestId("go-to-projection").click();
      assertThat(page.locator("h1")).hasText("在庫推移");
      assertThat(tulip.getByTestId("projection-unconfirmed")).hasCount(0);
      assertThat(firstFigure(tulip)).isEqualTo(before + 15);
      assertThat(problems).isEmpty();
    }
  }

  private Page openProjection(Browsers browsers, String password) {
    Page page = browsers.newPage(1280);
    page.onConsoleMessage(message -> {
      if (message.type().equals("error")) {
        problems.add(message.text());
      }
    });
    logIn(page, password);
    page.getByTestId("menu-projection").click();
    assertThat(page.locator("h1")).hasText("在庫推移");
    return page;
  }

  private void logIn(Page page, String password) {
    page.navigate(app.url("/staff/login"));
    page.getByTestId("login-name").fill("hanako");
    page.getByTestId("login-password").fill(password);
    page.getByTestId("login-submit").click();
    page.waitForURL(app.url("/staff/orders"));
  }

  private static Locator material(Page page, String name) {
    return page.getByRole(
        AriaRole.BUTTON, new Page.GetByRoleOptions().setName(name).setExact(true));
  }

  /** 今日の見込みの本数。 */
  private static long firstFigure(Locator row) {
    return Long.parseLong(
        row.getByTestId("projection-figure").first().innerText().strip().split("\\s+")[0]);
  }

  /** 入れ替えずに残っているかを見るため、今の main に印を付ける。 */
  private static void markMain(Page page) {
    page.evaluate("window.openedMain = document.querySelector('main')");
  }

  private static boolean mainIsKept(Page page) {
    return (Boolean) page.evaluate("document.querySelector('main') === window.openedMain");
  }

  private static boolean fitsWithoutScroll(Page page) {
    return (Boolean)
        page.getByTestId("projection-table")
            .evaluate("frame => frame.scrollWidth <= frame.clientWidth");
  }

  /** 表を残して知らせ、7 日間、絞り込みなしの部品とアドレスに戻っている。 */
  private static void assertNoChange(Page page, String opened) {
    assertThat(page.getByTestId("projection-failed")).hasText("表示を変えられませんでした。もう一度お試しください");
    assertThat(page.getByTestId("projection-date")).hasCount(7);
    assertThat(page.getByTestId("projection-days-7")).isChecked();
    assertThat(page.getByTestId("projection-result")).not().hasAttribute("aria-busy", "true");
    assertThat(page.getByTestId("projection-loading")).isHidden();
    assertThat(page).hasURL(opened);
  }

  /** 30 日間の表を矢印で右へ動かしても、花材名の列は同じ場所に残り、移った操作の場所も隠れない。 */
  private static void assertPinnedWhileScrolling(Page page) {
    Locator frame = page.getByTestId("projection-table");
    BoundingBox pinned = page.locator("tbody th.pinned").first().boundingBox();
    assertThat(fitsWithoutScroll(page)).isFalse();
    frame.focus();
    for (int press = 0; press < 5; press++) {
      page.keyboard().press("ArrowRight");
    }
    page.waitForFunction(
        "() => document.querySelector('[data-testid=projection-table]').scrollLeft > 0");
    BoundingBox moved = page.locator("tbody th.pinned").first().boundingBox();
    assertThat(moved.x).isEqualTo(pinned.x);
    Browsers.assertNoSidewaysScroll(page);

    Locator enterStock = page.getByTestId("projection-enter-stock").first();
    enterStock.focus();
    BoundingBox link = enterStock.boundingBox();
    BoundingBox cell =
        enterStock.locator("xpath=ancestor::tr/th[contains(@class,'pinned')]").boundingBox();
    assertThat(link.x).isGreaterThanOrEqualTo(cell.x + cell.width);
    frame.evaluate("frame => { frame.scrollLeft = 0; }");
  }

  /** 要件の 6 つの状態のどれかで、3 つの幅とも、横にはみ出さず、axe の違反がない（NFR9.6）。 */
  private static void assertState(Page page, String state) {
    try {
      for (int width : new int[] {375, 900, 1280}) {
        page.setViewportSize(width, 800);
        Browsers.assertNoSidewaysScroll(page);
        Browsers.assertAccessible(page);
      }
    } catch (AssertionError failure) {
      throw new AssertionError(state + "：" + failure.getMessage(), failure);
    }
  }

  /** 止めておいた答えを返す。ブラウザーがもう待つのをやめていれば、返す先がないので何もしない。 */
  private static void resumeAll(List<Route> held) {
    for (Route route : held) {
      try {
        route.resume();
      } catch (PlaywrightException closed) {
        assertThat(closed.getMessage()).isNotBlank();
      }
    }
  }
}
