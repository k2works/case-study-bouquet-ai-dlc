package com.example.bouquet.screen;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.RunningApp;
import com.example.bouquet.bootstrap.StaffSeed;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Route;
import com.microsoft.playwright.options.SelectOption;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** S2 受注一覧の、その場で一覧を変える動き（BR30.1、PD26、RD42）。 */
@Tag("u5")
@DisplayName("S2 受注一覧の範囲、絞り込み、ページ、内容の入れ替え")
class OrderDeskScreenIT {

  private static final String ORDERS = "/staff/orders";
  private static final String NOT_CHANGED = "表示を変えられませんでした。もう一度お試しください";

  @TempDir Path varDir;

  private RunningApp app;
  private final List<String> problems = new ArrayList<>();
  private LocalDate today;
  private String password;

  @AfterEach
  void stopApp() {
    if (app != null) {
      app.close();
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName(
      "範囲、届け日、出荷日、ページ、受注番号を選ぶと、入れ替える部分だけが変わり、選択欄は同じ要素のまま答えの並びと値になり、知らせの場所 1 つに答えの文が入る。操作の場所は決めたとおりに移る（BR30.1、NFR9.18、NFR9.19）")
  void changesListInPlace(String channel) {
    prepare();
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = openOrders(browsers);
      assertThat(page.getByTestId("order-count")).hasText("今日以降に出荷する受注：65 件。1 から 50 件を示しています");
      assertThat(page.locator("[data-part-status]")).hasCount(1);
      assertThat(page.locator("main [role=status]")).hasCount(1);
      assertThat(page.getByTestId("order-row")).hasCount(50);
      markMain(page);

      Locator shipping = page.getByTestId("shipping-date-filter");
      Locator delivery = page.getByTestId("delivery-date-filter");
      int deliveryOptions = delivery.locator("option").count();
      // selectOption は操作の場所を動かさないので、人が選ぶときと同じく、先に選択欄に移る
      shipping.focus();
      shipping.selectOption(day(7));
      assertThat(page.getByTestId("order-count")).hasText("条件に合う受注：1 件");
      assertThat(page.getByTestId("order-row")).hasCount(1);
      assertThat(page).hasURL(app.url(ORDERS + "?shippingDate=" + day(7)));
      assertThat(Browsers.focused(page)).isEqualTo("shipping-date-filter");
      assertThat(selectsAreKept(page)).isTrue();
      assertThat(shipping).hasValue(day(7));
      assertThat(delivery.locator("option")).hasCount(deliveryOptions);

      delivery.selectOption(day(8));
      assertThat(page.getByTestId("order-count")).hasText("条件に合う受注：1 件");
      assertThat(delivery).hasValue(day(8));

      // 範囲を切り替えると、ほかの範囲の日は「すべて」になる（BR30.1）
      scope(page, "past").check();
      assertThat(page.getByTestId("order-count")).hasText("過去に出荷した受注：3 件");
      assertThat(page).hasURL(app.url(ORDERS + "?scope=past"));
      assertThat(shipping).hasValue("");
      assertThat(delivery).hasValue("");
      assertThat(shipping.locator("option")).hasCount(3);
      assertThat(selectsAreKept(page)).isTrue();

      // 範囲は左右の矢印で選べる
      scope(page, "past").focus();
      page.keyboard().press("ArrowLeft");
      assertThat(page.getByTestId("order-count")).hasText("今日以降に出荷する受注：65 件。1 から 50 件を示しています");
      assertThat(page.evaluate("document.activeElement.value")).isEqualTo("upcoming");

      page.getByTestId("order-page-link").filter(hasText("次の 50 件")).first().focus();
      page.keyboard().press("Enter");
      assertThat(page.getByTestId("order-count")).hasText("今日以降に出荷する受注：65 件。51 から 65 件を示しています");
      assertThat(page.getByTestId("order-row")).hasCount(15);
      assertThat(page).hasURL(app.url(ORDERS + "?page=2"));
      assertThat(Browsers.focused(page)).isEqualTo("orders-table");

      Locator number = page.getByTestId("order-row").first().locator("a");
      String opened = number.innerText();
      number.focus();
      page.keyboard().press("Enter");
      assertThat(page.getByTestId("order-detail-heading")).hasText("受注 " + opened + " の内容");
      assertThat(Browsers.focused(page)).isEqualTo("order-detail-heading");
      assertThat(page.getByTestId("order-row").first().locator("a"))
          .hasAttribute("aria-current", "true");
      assertThat(page).hasURL(app.url(ORDERS + "?page=2&order=" + opened));

      // 絞り込みを変えると、内容を閉じる
      shipping.selectOption(day(6));
      assertThat(page.getByTestId("order-detail")).hasCount(0);
      assertThat(page).hasURL(app.url(ORDERS + "?shippingDate=" + day(6)));
      assertThat(mainIsKept(page)).isTrue();

      page.navigate(app.url(ORDERS + "?shippingDate=" + day(9)));
      assertThat(page.getByTestId("notice-info")).hasText("条件に合う受注はありません");
      page.getByTestId("filter-clear").focus();
      page.keyboard().press("Enter");
      assertThat(page.getByTestId("order-row")).hasCount(50);
      assertThat(Browsers.focused(page)).isEqualTo("delivery-date-filter");
      assertThat(shipping).hasValue("");
      assertThat(page).hasURL(app.url(ORDERS));
      assertThat(problems).isEmpty();
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("見つからない受注の答えでも一部だけを入れ替え、操作の場所はその文に移る（BR31.4、NFR9.18）")
  void movesFocusToNotFound(String channel) {
    prepare();
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = openOrders(browsers);
      markMain(page);
      // 受注番号のリンクの答えを、見つからない受注の答えに差し替える
      page.route(
          url -> url.contains("order="),
          route ->
              route.resume(
                  new Route.ResumeOptions().setUrl(app.url(ORDERS + "?order=A-99999999"))));

      page.getByTestId("order-row").first().locator("a").click();
      assertThat(page.getByTestId("order-not-found")).hasText("この受注は見つかりません");
      assertThat(Browsers.focused(page)).isEqualTo("order-not-found");
      assertThat(page.getByTestId("order-row")).hasCount(50);
      assertThat(mainIsKept(page)).isTrue();
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("答えが届かなければ、範囲、絞り込み、ページ、受注番号のどれでも、前の一覧と、範囲の切り替えと選択欄の並びと値を残して知らせる（RD42、NFR11.24）")
  void keepsListWhenAnswerMissing(String channel) {
    prepare();
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = openOrders(browsers);
      String opened = page.url();
      Locator shipping = page.getByTestId("shipping-date-filter");
      int options = shipping.locator("option").count();
      page.route(url -> url.contains("?"), Route::abort);

      List<Consumer<Page>> operations =
          List.of(
              // check() は押したあとに選ばれたことを確かめるが、答えが届かないと選び方は元に戻るので、
              // 戻るのが早いと check() が落ちる。押すだけにし、戻ったことは下で確かめる（Q23）
              each -> scope(each, "past").click(),
              each -> each.getByTestId("shipping-date-filter").selectOption(day(7)),
              each -> each.getByTestId("order-page-link").first().click(),
              each -> each.getByTestId("order-row").first().locator("a").click());
      for (Consumer<Page> operation : operations) {
        operation.accept(page);
        assertThat(page.getByTestId("orders-replace-failed")).hasText(NOT_CHANGED);
        assertThat(page.getByTestId("order-row")).hasCount(50);
        assertThat(scope(page, "upcoming")).isChecked();
        assertThat(shipping).hasValue("");
        assertThat(shipping.locator("option")).hasCount(options);
        assertThat(page.getByTestId("order-detail")).hasCount(0);
        assertThat(page).hasURL(opened);
      }
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName("一覧を読めない答えは、main をまるごと入れ替え、古い一覧と選択欄を残さない（BR32.1、Q14）")
  void replacesWholeScreenWhenListFails(String channel) {
    prepare();
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = openOrders(browsers);
      page.route(
          url -> url.contains("scope=past"),
          route ->
              route.fulfill(
                  new Route.FulfillOptions()
                      .setStatus(500)
                      .setContentType("text/html; charset=UTF-8")
                      .setBody(
                          "<!DOCTYPE html><html lang=\"ja\"><head><title>受注一覧</title></head>"
                              + "<body><main class=\"page stack\"><h1>受注一覧</h1>"
                              + "<div data-testid=\"orders-failed\"><p>受注を読み込めませんでした。もう一度お試しください</p>"
                              + "<p>問い合わせの番号：abcd1234</p></div></main></body></html>")));

      scope(page, "past").check();
      assertThat(page.getByTestId("orders-failed")).containsText("問い合わせの番号：abcd1234");
      assertThat(page.getByTestId("order-row")).hasCount(0);
      assertThat(page.locator("select")).hasCount(0);
      assertThat(page.locator("[data-part=orders]")).hasCount(0);
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @DisplayName(
      "得意先が C1 から注文すると、スタッフは S2 で出荷日を絞り込み、その受注を開ける。花束の構成と花材の名前を直してから開き直すと、本数は注文時、名前は今の名前になる。「過去」では、最初の状態の過去の 3 件が新しい順に並ぶ（US3.2、US3.3、BR31.3、BR29.2）")
  void followsOrderFromEntryToDetail(String channel) {
    StaffSeed.insertSampleData(varDir);
    password = StaffSeed.register(varDir, "hanako", "架空 花子");
    app = RunningApp.start(varDir, RunningApp.freePort());
    try (Browsers browsers = Browsers.open(channel)) {
      Page customer = browsers.newPage(375);
      customer.navigate(app.url("/"));
      customer.getByTestId("bouquet-order").first().click();
      customer.getByTestId("delivery-date").selectOption(new SelectOption().setIndex(1));
      LocalDate shippingDate =
          LocalDate.parse(customer.getByTestId("delivery-date").inputValue()).minusDays(1);
      customer.getByTestId("recipient-name").fill("見本 通子");
      customer.getByTestId("recipient-address").fill("架空県見本市見本町 1-2-3");
      customer.getByTestId("recipient-phone").fill("000-0000-0000");
      customer.getByTestId("customer-name").fill("見本 花子");
      customer.getByTestId("customer-phone").fill("000-0000-0001");
      customer.getByTestId("order-confirm").click();
      customer.getByTestId("order-place").click();
      String number = customer.getByTestId("order-number").innerText();

      Page page = openOrders(browsers);
      page.getByTestId("shipping-date-filter").selectOption(shippingDate.toString());
      assertThat(page.getByTestId("order-count")).hasText(Pattern.compile("条件に合う受注：[0-9]+ 件"));
      page.getByTestId("order-row").locator("a").filter(hasText(number)).click();
      assertThat(page.getByTestId("order-detail-heading")).hasText("受注 " + number + " の内容");
      String bouquetName =
          page.getByTestId("order-detail").locator("dt:text-is('花束') + dd").innerText();
      List<String> ordered = page.getByTestId("order-detail").locator("ul li").allInnerTexts();
      String detailAddress = page.url();

      page.getByTestId("menu-bouquets").click();
      page.getByTestId("bouquet-row")
          .filter(new Locator.FilterOptions().setHasText(bouquetName))
          .first()
          .getByTestId("bouquet-edit")
          .click();
      String materialName =
          page.getByTestId("recipe-material").first().locator("option:checked").innerText();
      Locator quantity = page.getByTestId("recipe-quantity").first();
      quantity.fill(String.valueOf(Integer.parseInt(quantity.inputValue()) + 1));
      page.getByTestId("bouquet-save").click();
      assertThat(page.getByTestId("notice-success")).hasText("保存しました");

      page.getByTestId("menu-materials").click();
      page.getByTestId("material-row")
          .filter(new Locator.FilterOptions().setHasText(materialName))
          .first()
          .getByTestId("material-edit")
          .click();
      page.getByTestId("material-name").fill(materialName + "（改）");
      page.getByTestId("material-save").click();
      assertThat(page.getByTestId("notice-success")).hasText("保存しました");

      page.navigate(detailAddress);
      List<String> renamed =
          ordered.stream()
              .map(line ->
                  line.startsWith(materialName + " ")
                      ? materialName + "（改）" + line.substring(materialName.length())
                      : line)
              .toList();
      assertThat(renamed).isNotEqualTo(ordered);
      assertThat(page.getByTestId("order-detail").locator("ul li"))
          .hasText(renamed.toArray(String[]::new));

      scope(page, "past").check();
      assertThat(page.getByTestId("order-count")).hasText("過去に出荷した受注：3 件");
      assertThat(page.getByTestId("order-row").locator("td:nth-of-type(5)"))
          .hasText(new String[] {"例 六郎", "例 七子", "例 八郎"});
      assertThat(problems).isEmpty();
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"chrome", "msedge"})
  @Tag("u8")
  @DisplayName(
      "作り直したデータで、S2 の「電話の注文を入力する」から S7 で電話の注文を受け付けられ、S2 に知らせと「電話」の目印付きで載る。架空のデータの受注には目印がない（NFR13.12、RD64）")
  void acceptsPhoneOrderAfterRebuilding(String channel) {
    StaffSeed.insertSampleData(varDir);
    password = StaffSeed.register(varDir, "hanako", "架空 花子");
    app = RunningApp.start(varDir, RunningApp.freePort());
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = openOrders(browsers);
      assertThat(page.getByTestId("order-row")).not().hasCount(0);
      assertThat(page.getByTestId("order-row").locator(".channel-mark")).hasCount(0);

      page.getByTestId("phone-order-new").click();
      assertThat(page.locator("h1")).hasText("電話の注文を入力する");
      page.getByTestId("phone-order-bouquet").selectOption(new SelectOption().setIndex(1));
      page.getByTestId("delivery-date").selectOption(new SelectOption().setIndex(1));
      page.getByTestId("recipient-name").fill("見本 電子");
      page.getByTestId("recipient-address").fill("架空県見本市見本町 4-5-6");
      page.getByTestId("recipient-phone").fill("000-0000-0002");
      page.getByTestId("customer-name").fill("見本 話子");
      page.getByTestId("customer-phone").fill("000-0000-0003");
      page.getByTestId("phone-order-confirm").click();
      assertThat(page.locator("h1")).hasText("電話の注文の内容を確かめる");
      page.getByTestId("phone-order-place").click();

      Locator notice = page.getByTestId("phone-order-notice");
      assertThat(notice).containsText(Pattern.compile("電話の注文 A-\\d{4,} を受け付けました"));
      String number = notice.innerText().replaceAll("(?s).*電話の注文 (A-\\d{4,}) .*", "$1");
      assertThat(page.getByTestId("order-detail-heading")).hasText("受注 " + number + " の内容");
      assertThat(page.getByTestId("order-detail").locator(".channel-mark")).hasText("電話");
      assertThat(
              page.getByTestId("order-row")
                  .filter(new Locator.FilterOptions().setHasText(number))
                  .getByTestId("order-mark")
                  .locator(".channel-mark"))
          .hasText("電話");
      assertThat(page.getByTestId("order-row").locator(".channel-mark")).hasCount(1);
      assertThat(problems).isEmpty();
    }
  }

  /** 架空のデータ（今日以降 4 件、過去 3 件）に、6 日後に出荷する 60 件と、7 日後に出荷する 1 件を足して起動する。 */
  private void prepare() {
    StaffSeed.insertSampleData(varDir);
    password = StaffSeed.register(varDir, "hanako", "架空 花子");
    StaffSeed.placeOrders(varDir, 6, 60, "見本 六郎");
    StaffSeed.placeOrders(varDir, 7, 1, "見本 七郎");
    today = LocalDate.now(ZoneOffset.ofHours(9));
    app = RunningApp.start(varDir, RunningApp.freePort());
  }

  private Page openOrders(Browsers browsers) {
    Page page = browsers.newPage(1280);
    page.onConsoleMessage(message -> {
      if (message.type().equals("error") && !message.text().contains("Failed to load resource")) {
        problems.add(message.text());
      }
    });
    page.navigate(app.url("/staff/login"));
    page.getByTestId("login-name").fill("hanako");
    page.getByTestId("login-password").fill(password);
    page.getByTestId("login-submit").click();
    page.waitForURL(app.url(ORDERS));
    assertThat(page.locator("h1")).hasText("受注一覧");
    return page;
  }

  private String day(int days) {
    return today.plusDays(days).toString();
  }

  /** 範囲のラジオボタン。U1 のキーボードの試験（main の最初の止まり先に印がない）を変えないため、試験の印は付けていない。 */
  private static Locator scope(Page page, String value) {
    // 取り消しのフォームにも同じ名前の見えない欄があるので、範囲の選択欄に絞る（U9 の Q20）
    return page.locator("#order-choice input[name=scope][value=" + value + "]");
  }

  private static Locator.FilterOptions hasText(String text) {
    return new Locator.FilterOptions().setHasText(Pattern.compile("^" + text + "$"));
  }

  /** 入れ替えずに残っているかを見るため、今の main と選択欄に印を付ける。 */
  private static void markMain(Page page) {
    page.evaluate(
        "window.openedMain = document.querySelector('main');"
            + "window.openedSelects = [...document.querySelectorAll('select')];");
  }

  private static boolean mainIsKept(Page page) {
    return (Boolean) page.evaluate("document.querySelector('main') === window.openedMain");
  }

  private static boolean selectsAreKept(Page page) {
    return (Boolean)
        page.evaluate(
            "window.openedSelects.every((select) => document.contains(select))"
                + " && document.querySelectorAll('select').length === window.openedSelects.length");
  }
}
