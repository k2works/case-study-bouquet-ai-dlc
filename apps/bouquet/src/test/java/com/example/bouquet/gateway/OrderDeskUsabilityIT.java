package com.example.bouquet.gateway;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.ordering.application.OrderChannel;
import com.example.bouquet.ordering.application.OrderCheckResult;
import com.example.bouquet.ordering.application.OrderInput;
import com.example.bouquet.ordering.application.PlacementResult;
import com.example.bouquet.screen.Browsers;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Route;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * S2 受注一覧の使いやすさ（RD44、NFR9.17 から
 * NFR9.19、NFR10.8、NFR10.9）。一覧と内容を読めない状態は、故障させる部品がある試験のアプリにしかないので、試験のアプリの上で動かす。
 *
 * <p>受注は、ほかの試験より古い 2001 年 2 月の過去に入れる。今日以降の受注を増やすと、U1 の一覧の試験（全件が 1 ページに収まる前提）を崩すため。
 */
@Tag("u5")
@DisplayName("S2 受注一覧の使いやすさ")
class OrderDeskUsabilityIT extends EntryTestApp {

  private static final String ORDERS = "/staff/orders";
  private static final ZoneOffset JAPAN = ZoneOffset.ofHours(9);

  /** 101 件を出荷する日。過去の一番古い日にして、選択欄の最後に来るようにする。 */
  private static final LocalDate MANY_DAY = LocalDate.parse("2001-02-20");

  /** 1 件だけを出荷する日。届け日の選択欄で、MANY_DAY と組み合わせると 0 件になる日を作る。 */
  private static final LocalDate OTHER_DAY = LocalDate.parse("2001-02-22");

  private static final String MANY = ORDERS + "?scope=past&shippingDate=" + MANY_DAY;
  private static final String NONE = MANY + "&deliveryDate=" + OTHER_DAY.plusDays(1);

  /** 区切りのない、上限いっぱいの文字（BR31.2、NFR10.8）。 */
  private static final String LONG_NAME = "W".repeat(50);

  private static final String LONG_ADDRESS = ("M".repeat(66) + "\n").repeat(2) + "M".repeat(66);
  private static final String LONG_MESSAGE = "M".repeat(100) + "\n" + "M".repeat(99);

  /** 画面の写真の置き場所。アプリのフォルダーの target の中。 */
  private static final Path SCREENS = Path.of("target", "u5-screens");

  /** 取り消しの画面の写真の置き場所（U9 の Step 42）。 */
  private static final Path CANCEL_SCREENS = Path.of("target", "u9-screens");

  private static String longOrder;

  private String channel = "";
  private int shots;

  private String password;
  private String loginName;

  @BeforeEach
  void prepare() {
    loginName = "usable-" + UUID.randomUUID();
    password = registerStaff(loginName);
    if (longOrder != null) {
      return;
    }
    String bouquetId = registerBouquet("使いやすさの花束", "3");
    longOrder =
        place(bouquetId, MANY_DAY, LocalTime.of(9, 0), LONG_NAME, LONG_ADDRESS, LONG_MESSAGE);
    IntStream.range(0, 100)
        .forEach(i -> place(bouquetId, MANY_DAY, LocalTime.of(10, 0), "見本 一郎", "架空県見本市 1-2-3", ""));
    place(bouquetId, OTHER_DAY, LocalTime.of(10, 0), "見本 二郎", "架空県見本市 2-3-4", "");
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName(
      "今日以降、過去、絞り込みで 0 件、受注がない、51 件以上の 1 ページ目と途中と最後、内容を開いた、見つからない、一覧を読めない、内容を読めない、読み込み中、入れ替えの失敗の 13 の状態で、axe の違反がなく、幅 1,280 で横に動かさずに見られる（NFR9.17、NFR10.8）")
  void showsEveryStateAccessibly(String channel) {
    this.channel = channel;
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = browsers.newPage(1280);
      logIn(page);
      check(page, "今日以降", ORDERS);
      check(page, "過去", ORDERS + "?scope=past");
      check(page, "絞り込みで 0 件", NONE);
      assertThat(page.getByTestId("notice-info")).hasText("条件に合う受注はありません");
      check(page, "51 件以上の 1 ページ目", MANY);
      check(page, "51 件以上の途中のページ", MANY + "&page=2");
      check(page, "51 件以上の最後のページ", MANY + "&page=3");
      check(page, "内容を開いた", MANY + "&order=" + longOrder);
      assertThat(page.getByTestId("order-detail")).containsText(LONG_NAME);
      check(page, "見つからない", MANY + "&order=A-99999999");
      assertThat(page.getByTestId("order-not-found")).isVisible();
      whileOrderListBreaks(() -> check(page, "一覧を読めない", ORDERS + "?scope=past"));
      whileOrderReadingBreaks(() -> check(page, "内容を読めない", MANY + "&order=" + longOrder));
      at(
          OffsetDateTime.parse("2000-01-05T10:00:00+09:00"),
          () -> {
            Page fresh = browsers.newPage(1280);
            logIn(fresh);
            check(fresh, "受注がない", ORDERS + "?scope=past");
            assertThat(fresh.getByTestId("notice-info")).hasText("過去の受注はありません");
            return null;
          });

      page.navigate(url(MANY));
      List<Route> held = new ArrayList<>();
      page.route(address -> address.contains("page=2"), held::add);
      page.getByTestId("order-page-link").first().click();
      assertThat(page.getByTestId("orders-loading")).isVisible();
      assertUsable(page, "読み込み中");
      held.forEach(Route::abort);
      assertThat(page.getByTestId("orders-replace-failed")).isVisible();
      assertUsable(page, "入れ替えの失敗");
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("キーボードだけで、範囲を左右の矢印で選ぶ、絞り込む、ページを移る、内容を開く、「絞り込みを解く」を終えられる（NFR9.18、NFR9.19）")
  void worksWithKeyboardOnly(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = browsers.newPage(1280);
      logIn(page);
      page.locator("#order-choice input[name=scope][value=upcoming]").focus();
      page.keyboard().press("ArrowRight");
      assertThat(page.getByTestId("order-count")).containsText("過去に出荷した受注：");

      page.keyboard().press("Tab");
      assertThat(Browsers.focused(page)).isEqualTo("delivery-date-filter");
      page.keyboard().press("Tab");
      assertThat(Browsers.focused(page)).isEqualTo("shipping-date-filter");
      page.keyboard().press("End");
      assertThat(page.getByTestId("order-count")).hasText("条件に合う受注：101 件。1 から 50 件を示しています");
      assertThat(Browsers.focused(page)).isEqualTo("shipping-date-filter");

      page.keyboard().press("Tab");
      assertThat(Browsers.focused(page)).isEqualTo("order-page-link");
      page.keyboard().press("Enter");
      assertThat(page.getByTestId("order-count")).hasText("条件に合う受注：101 件。51 から 100 件を示しています");
      assertThat(Browsers.focused(page)).isEqualTo("orders-table");

      page.keyboard().press("Tab");
      String opened = (String) page.evaluate("document.activeElement.textContent");
      page.keyboard().press("Enter");
      assertThat(page.getByTestId("order-detail-heading")).hasText("受注 " + opened + " の内容");
      assertThat(Browsers.focused(page)).isEqualTo("order-detail-heading");

      page.getByTestId("delivery-date-filter").focus();
      page.keyboard().press("End");
      assertThat(page.getByTestId("order-count")).hasText("条件に合う受注：101 件。1 から 50 件を示しています");
      page.keyboard().press("ArrowUp");
      assertThat(page.getByTestId("notice-info")).hasText("条件に合う受注はありません");
      page.keyboard().press("Tab");
      page.keyboard().press("Tab");
      assertThat(Browsers.focused(page)).isEqualTo("filter-clear");
      page.keyboard().press("Enter");
      assertThat(page.getByTestId("order-count")).containsText("過去に出荷した受注：");
      assertThat(Browsers.focused(page)).isEqualTo("delivery-date-filter");
      assertThat(page.getByTestId("shipping-date-filter")).hasValue("");
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("受注番号を押して内容を読めない（500）ときは、一覧を残したまま内容の部分だけを入れ替え、操作の場所を故障の文に移す（NFR9.18、NFR11.24）")
  void movesFocusToDetailFailure(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = browsers.newPage(1280);
      logIn(page);
      page.navigate(url(MANY));
      assertThat(page.getByTestId("order-row")).hasCount(50);
      page.evaluate("document.querySelector('main').dataset.kept = 'yes'");

      whileOrderReadingBreaks(() -> {
        page.getByTestId("order-row").first().locator("a").click();
        assertThat(page.getByTestId("order-detail-failed")).isVisible();
        return null;
      });
      assertThat(Browsers.focused(page)).isEqualTo("order-detail-failed");
      assertThat(page.getByTestId("order-row")).hasCount(50);
      assertThat(page.evaluate("document.querySelector('main').dataset.kept")).isEqualTo("yes");
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName(
      "JavaScript を止めても、「表示する」、ページの移動、内容を開く、「絞り込みを解く」の流れを通せて、示す内容は JavaScript があるときと同じ（NFR10.9）")
  void worksWithoutScripts(String channel) {
    try (Browsers browsers = Browsers.open(channel)) {
      Page plain = browsers.newPageWithoutScripts(1280);
      Page scripted = browsers.newPage(1280);
      logIn(plain);
      logIn(scripted);

      plain.locator("#order-choice input[name=scope][value=past]").check();
      plain.getByTestId("order-show").click();
      assertThat(plain.getByTestId("order-count")).containsText("過去に出荷した受注：");
      assertSameAsScripted(plain, scripted);

      plain.getByTestId("shipping-date-filter").selectOption(MANY_DAY.toString());
      plain.getByTestId("order-show").click();
      assertThat(plain.getByTestId("order-count")).hasText("条件に合う受注：101 件。1 から 50 件を示しています");
      assertSameAsScripted(plain, scripted);

      plain.getByTestId("order-page-link").first().click();
      assertThat(plain.getByTestId("order-count")).hasText("条件に合う受注：101 件。51 から 100 件を示しています");
      assertSameAsScripted(plain, scripted);

      plain.getByTestId("order-row").first().locator("a").click();
      assertThat(plain.getByTestId("order-detail")).isVisible();
      assertSameAsScripted(plain, scripted);

      plain.getByTestId("delivery-date-filter").selectOption(OTHER_DAY.plusDays(1).toString());
      plain.getByTestId("order-show").click();
      assertThat(plain.getByTestId("notice-info")).hasText("条件に合う受注はありません");
      assertSameAsScripted(plain, scripted);

      plain.getByTestId("filter-clear").click();
      assertThat(plain.getByTestId("order-count")).containsText("過去に出荷した受注：");
      assertThat(plain.getByTestId("shipping-date-filter")).hasValue("");
      assertSameAsScripted(plain, scripted);
    }
  }

  @ParameterizedTest
  @Tag("u9")
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName(
      "取り消しの 11 の状態（内容の 3 つ、確認の窓、知らせの 3 つ、故障、読めない、受注番号を読めない、取り消した電話の受注）で、axe の違反がなく、幅 1,280 と 768 と 200% の拡大で、横に動かさずに使える（BR45.7、RD72、NFR9.25、NFR10.14）")
  void showsCancelStatesAccessibly(String channel) {
    OffsetDateTime now = OffsetDateTime.now(JAPAN);
    LocalDate today = now.toLocalDate();
    String bouquetId =
        registerBouquet("取り消しの使いやすさの花束 " + UUID.randomUUID().toString().substring(0, 8), "1");
    String open = placeNow(bouquetId, today.plusDays(4), OrderChannel.WEB, now);
    String onTheDay = placeNow(bouquetId, today, OrderChannel.WEB, now.minusDays(3));
    String cancelled = placeNow(bouquetId, today.plusDays(4), OrderChannel.WEB, now);
    String phone = placeNow(bouquetId, today.plusDays(4), OrderChannel.PHONE, now);
    ordering.cancelOrder(cancelled, now);
    ordering.cancelOrder(phone, now);
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = browsers.newPage(1280);
      logIn(page);
      shoot(page, channel, "取り消せる内容", ORDERS + "?order=" + open);
      shoot(
          page, channel, "出荷日の前日を過ぎた内容", ORDERS + "?shippingDate=" + today + "&order=" + onTheDay);
      shoot(page, channel, "取り消した内容", ORDERS + "?order=" + cancelled);
      page.navigate(url(ORDERS + "?order=" + open));
      page.getByTestId("order-cancel").click();
      assertThat(page.getByTestId("cancel-dialog")).isVisible();
      shootHere(page, channel, "確認の窓");
      page.keyboard().press("Escape");
      shoot(page, channel, "取り消しました", ORDERS + "?order=" + cancelled + "&cancel=done");
      shoot(page, channel, "すでに取り消されています", ORDERS + "?order=" + cancelled + "&cancel=already");
      shoot(
          page,
          channel,
          "取り消せませんでした",
          ORDERS + "?shippingDate=" + today + "&order=" + onTheDay + "&cancel=tooLate");
      page.navigate(url(ORDERS + "?order=" + open));
      page.getByTestId("order-cancel").click();
      whileOrderCancelBreaks(() -> {
        page.getByTestId("cancel-confirm").click();
        assertThat(page.getByTestId("cancel-notice")).containsText("受注を取り消せませんでした");
        return null;
      });
      shootHere(page, channel, "取り消しの故障");
      whileOrderListBreaks(() ->
          shoot(page, channel, "取り消したが読めない", ORDERS + "?order=" + cancelled + "&cancel=done"));
      page.navigate(url(ORDERS + "?order=" + open));
      page.evaluate(
          "document.querySelector('[data-testid=order-cancel-form] input[name=order]').value = 'A-12'");
      page.getByTestId("order-cancel").click();
      assertThat(page.getByTestId("cancel-notice")).hasText("この受注は見つかりません。一覧から受注を選び直してください");
      shootHere(page, channel, "受注番号を読めない");
      shoot(page, channel, "取り消した電話の受注", ORDERS + "?order=" + phone + "&phoneOrder=resent");
      assertThat(page.getByTestId("phone-order-notice")).containsText("は取り消されています");
    }
  }

  @ParameterizedTest
  @Tag("u9")
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("「取り消し」と「電話、取り消し」の目印と、取り消せない理由は文字で示し、色だけで見分けさせない（BR45.1、BR45.7、NFR9.25）")
  void marksCancelWithText(String channel) {
    OffsetDateTime now = OffsetDateTime.now(JAPAN);
    LocalDate today = now.toLocalDate();
    String bouquetId =
        registerBouquet("取り消しの目印の花束 " + UUID.randomUUID().toString().substring(0, 8), "1");
    String web = placeNow(bouquetId, today.plusDays(4), OrderChannel.WEB, now);
    String phone = placeNow(bouquetId, today.plusDays(4), OrderChannel.PHONE, now);
    ordering.cancelOrder(web, now);
    ordering.cancelOrder(phone, now);
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = browsers.newPage(1280);
      logIn(page);
      page.navigate(url(ORDERS + "?shippingDate=" + today.plusDays(4) + "&order=" + web));
      assertThat(page.getByTestId("order-detail").locator(".status-mark")).hasText("取り消し");
      assertThat(page.getByTestId("order-cancel-state")).hasText("この受注は取り消しました");
      page.navigate(url(ORDERS + "?shippingDate=" + today.plusDays(4) + "&order=" + phone));
      assertThat(page.getByTestId("order-detail").locator("dt:text-is('目印') + dd"))
          .hasText("電話、取り消し");
      assertThat(page.getByTestId("order-detail").locator(".channel-mark")).hasText("電話");
      assertThat(page.getByTestId("order-detail").locator(".status-mark")).hasText("取り消し");
      assertThat(
              page.getByTestId("order-row")
                  .filter(new Locator.FilterOptions().setHasText(phone))
                  .getByTestId("order-mark"))
          .hasText("電話、取り消し");
    }
  }

  /** 開いて、取り消しの画面の写真を撮り、使えることを確かめる。 */
  private Void shoot(Page page, String channel, String state, String address) {
    page.navigate(url(address));
    assertThat(page.locator("h1")).hasText("受注一覧");
    shootHere(page, channel, state);
    return null;
  }

  /**
   * axe の違反がなく、幅 1,280 と 768 と、200% の拡大に当たる 640 で、横に動かさずに使える。人が見て確かめるため（NFR9.25）、1,280 と 768
   * の画面の写真を {@code target/u9-screens/} に残す。
   */
  private static void shootHere(Page page, String channel, String state) {
    try {
      Browsers.assertAccessible(page);
      int height = page.viewportSize().height;
      for (int width : List.of(1280, 768, 640)) {
        page.setViewportSize(width, height);
        Browsers.assertNoSidewaysScroll(page);
        if (width != 640) {
          page.screenshot(
              new Page.ScreenshotOptions()
                  .setPath(CANCEL_SCREENS.resolve(channel + "-" + state + "-" + width + ".png"))
                  .setFullPage(true));
        }
      }
      page.setViewportSize(1280, height);
    } catch (AssertionError failure) {
      throw new AssertionError(state + "：" + failure.getMessage(), failure);
    }
  }

  /** 決めた日に出荷する受注を、決めた経路と日時で確定する。届け日は出荷日の翌日。 */
  private String placeNow(
      String bouquetId, LocalDate shippingDate, OrderChannel channel, OffsetDateTime orderedAt) {
    OrderInput input =
        new OrderInput(
            bouquetId,
            shippingDate.plusDays(1).toString(),
            new OrderInput.RecipientInput("見本 三郎", "架空県見本市 3-4-5", "000-0000-0002"),
            "",
            new OrderInput.CustomerInput("見本 花子", "000-0000-0001", ""));
    OrderCheckResult checked = ordering.checkOrder(input, orderedAt);
    assertThat(checked).isInstanceOf(OrderCheckResult.Ok.class);
    PlacementResult placed =
        ordering.placeOrder(
            input,
            ((OrderCheckResult.Ok) checked).quote(),
            UUID.randomUUID().toString(),
            channel,
            orderedAt);
    assertThat(placed).isInstanceOf(PlacementResult.Placed.class);
    return ((PlacementResult.Placed) placed).orderNumber();
  }

  private void logIn(Page page) {
    page.navigate(url("/staff/login"));
    page.getByTestId("login-name").fill(loginName);
    page.getByTestId("login-password").fill(password);
    page.getByTestId("login-submit").click();
    page.waitForURL(url(ORDERS));
  }

  private Void check(Page page, String state, String address) {
    page.navigate(url(address));
    assertThat(page.locator("h1")).hasText("受注一覧");
    assertUsable(page, state);
    return null;
  }

  /** JavaScript を止めた画面と同じアドレスを、JavaScript のある画面で開き、示す内容を比べる。 */
  private static void assertSameAsScripted(Page plain, Page scripted) {
    scripted.navigate(plain.url());
    assertThat(scripted.getByTestId("order-count"))
        .hasText(plain.getByTestId("order-count").innerText());
    assertThat(scripted.getByTestId("orders").innerText())
        .isEqualTo(plain.getByTestId("orders").innerText());
  }

  /**
   * axe の違反がなく、画面と一覧の表の枠と内容を、横に動かさずに見られる。人が見て確かめるため（NFR9.20）、画面の写真を {@code target/u5-screens/} に残す。
   */
  private void assertUsable(Page page, String state) {
    page.screenshot(
        new Page.ScreenshotOptions()
            .setPath(SCREENS.resolve(channel + "-" + (++shots) + "-" + state + ".png"))
            .setFullPage(true));
    try {
      Browsers.assertNoSidewaysScroll(page);
      assertThat(
              page.evaluate(
                  "[...document.querySelectorAll('.table-frame')]"
                      + ".every((frame) => frame.scrollWidth <= frame.clientWidth)"))
          .isEqualTo(true);
      Browsers.assertAccessible(page);
    } catch (AssertionError failure) {
      throw new AssertionError(state + "：" + failure.getMessage(), failure);
    }
  }

  private String url(String path) {
    return "http://localhost:" + port + path;
  }

  /** 決めた日に出荷する受注を、その 10 日前の決めた時刻に受けたことにして確定する。届け日は出荷日の翌日。 */
  private String place(
      String bouquetId,
      LocalDate shippingDate,
      LocalTime time,
      String recipient,
      String address,
      String message) {
    OffsetDateTime orderedAt = shippingDate.minusDays(10).atTime(time).atOffset(JAPAN);
    OrderInput input =
        new OrderInput(
            bouquetId,
            shippingDate.plusDays(1).toString(),
            new OrderInput.RecipientInput(recipient, address, "000-0000-0000"),
            message,
            new OrderInput.CustomerInput("見本 花子", "000-0000-0001", ""));
    OrderCheckResult checked = ordering.checkOrder(input, orderedAt);
    assertThat(checked).isInstanceOf(OrderCheckResult.Ok.class);
    PlacementResult placed =
        ordering.placeOrder(
            input,
            ((OrderCheckResult.Ok) checked).quote(),
            UUID.randomUUID().toString(),
            OrderChannel.WEB,
            orderedAt);
    assertThat(placed).isInstanceOf(PlacementResult.Placed.class);
    return ((PlacementResult.Placed) placed).orderNumber();
  }
}
