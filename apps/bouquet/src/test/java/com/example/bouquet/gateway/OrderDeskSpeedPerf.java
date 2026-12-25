package com.example.bouquet.gateway;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.PerfReport;
import com.example.bouquet.bootstrap.PerfSeed;
import com.example.bouquet.ordering.FullInputs;
import com.example.bouquet.ordering.application.OrderChannel;
import com.example.bouquet.ordering.application.OrderCheckResult;
import com.example.bouquet.ordering.application.OrderInput;
import com.example.bouquet.ordering.application.PlacementResult;
import com.example.bouquet.productcatalog.application.BouquetInput;
import com.example.bouquet.productcatalog.application.BouquetView;
import com.example.bouquet.productcatalog.application.CatalogSaveResult;
import com.example.bouquet.screen.Browsers;
import com.microsoft.playwright.ElementHandle;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.SelectOption;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * S2 受注一覧の速さ（U5 の PD27、NFR1.17 から NFR1.20）。故障を起こす部品は試験のアプリにしかないので、試験のアプリの上で、Playwright
 * で操作の直前から見える条件が満たされるまでを測る。 ふだんの検査には入れず、bouquet:perf で動かす。
 *
 * <p>試験のアプリの保存先はアプリが開いたままなので、`PerfSeed.insert` では入れられない。同じ内訳（今日から 7 日間に 400 件、過ぎた 30 日間に 200 件、7
 * 日後から 22 日間に 400 件、どれも上限いっぱいの入力）を、Ordering の確定で入れる。今日以降は 800 件で 16 ページになる。
 */
@DisplayName("S2 受注一覧の速さ")
class OrderDeskSpeedPerf extends EntryTestApp {

  /** 1 回目は数えないので、20 回を数えるには 21 回動かす。 */
  private static final int ROUNDS = 21;

  private static final double REQUIRED_RATIO = 19.0 / 20;
  private static final int IN_SEVEN_DAYS = 400;
  private static final int PAST = 200;
  private static final int LATER = 400;
  private static final int LINES = 10;
  private static final int STOCK_AGE_DAYS = 30;
  private static final String ORDERS = "/staff/orders";

  /** S2 の項目の数。開く 4、一部の入れ替え 7、JavaScript なし 3、故障と見つからない 4。 */
  private static final int ITEMS = 18;

  private final PerfReport report = new PerfReport();
  private final OffsetDateTime now = OffsetDateTime.now(ZoneId.of("Asia/Tokyo"));
  private final LocalDate today = now.toLocalDate();

  @Test
  @DisplayName(
      "S2 を開く、一部の入れ替え、JavaScript を止めたとき、故障と見つからないときの 18 の項目が、どれも 20 回中 19 回以上 2 秒以内に見える（NFR1.17 から NFR1.20）")
  void showsOrderDeskWithinTwoSeconds() {
    String number = insertData();
    String name = "speed-" + UUID.randomUUID();
    String password = registerStaff(name);
    try (Browsers browsers = Browsers.open("chrome")) {
      Page page = browsers.newPage(1280);
      Page plain = browsers.newPageWithoutScripts(1280);
      logIn(page, name, password);
      logIn(plain, name, password);
      for (int round = 0; round < ROUNDS; round++) {
        measureOpening(page, number);
        measureReplacing(page);
        measureWithoutScripts(plain);
        measureFaults(page, number);
      }
    }
    report.note(
        "データ：構成 %d 行の花束で、上限いっぱいの入力の受注 %d 件（今日から 7 日間に %d 件、過ぎた 30 日間に %d 件、7 日後から 22 日間に %d 件。どの内訳も 1 割が電話の受注で、1 割が取り消した受注）"
            .formatted(LINES, IN_SEVEN_DAYS + PAST + LATER, IN_SEVEN_DAYS, PAST, LATER));
    report.note("時間は、Playwright で、操作の直前から、見える条件が満たされるまで（Chrome、幅 1,280）");
    report.write("order-desk.md", "S2 受注一覧の速さ（PD27、NFR1.17 から NFR1.20）");

    assertThat(report.times()).hasSize(ITEMS);
    assertThat(report.times().values()).allMatch(times -> times.size() == ROUNDS - 1);
    assertThat(report.slowerThan(REQUIRED_RATIO)).isEmpty();
  }

  private void measureOpening(Page page, String number) {
    open(page, "S2 を開く 今日以降の 1 ページ目", ORDERS, "order-row");
    open(page, "S2 を開く 今日以降の 16 ページ目", ORDERS + "?page=16", "order-row");
    open(page, "S2 を開く 過去の 1 ページ目", ORDERS + "?scope=past", "order-row");
    open(page, "S2 を開く 内容を開いた", ORDERS + "?order=" + number, "order-detail");
  }

  private void measureReplacing(Page page) {
    page.navigate(url(ORDERS));
    replace(
        page, "入れ替え 範囲", () -> page.locator("#order-choice input[name=scope][value=past]").check());
    replace(
        page,
        "入れ替え 届け日",
        () ->
            page.getByTestId("delivery-date-filter").selectOption(new SelectOption().setIndex(1)));
    replace(
        page,
        "入れ替え 出荷日",
        () ->
            page.getByTestId("shipping-date-filter").selectOption(new SelectOption().setIndex(2)));
    page.navigate(url(ORDERS));
    replace(page, "入れ替え 次の 50 件", () -> pageLink(page, "次の 50 件").click());
    replace(page, "入れ替え 前の 50 件", () -> pageLink(page, "前の 50 件").click());
    replace(page, "入れ替え 受注番号", () -> page.getByTestId("order-row").first().locator("a").click());
    page.navigate(url(ORDERS + "?shippingDate=" + today + "&deliveryDate=" + today.plusDays(3)));
    replace(page, "入れ替え 絞り込みを解く", () -> page.getByTestId("filter-clear").click());
  }

  private void measureWithoutScripts(Page plain) {
    plain.navigate(url(ORDERS));
    plain.locator("#order-choice input[name=scope][value=past]").check();
    reload(plain, "JavaScript なし 表示する", () -> plain.getByTestId("order-show").click());
    reload(
        plain,
        "JavaScript なし 受注番号",
        () -> plain.getByTestId("order-row").first().locator("a").click());
    reload(plain, "JavaScript なし ページの移動", () -> pageLink(plain, "次の 50 件").click());
  }

  private void measureFaults(Page page, String number) {
    String detail = ORDERS + "?order=" + number;
    whileOrderListBreaks(() -> open(page, "故障 一覧を読めない", ORDERS, "orders-failed"));
    whileOrderReadingBreaks(() -> open(page, "故障 内容の受注を読めない", detail, "order-detail-failed"));
    whileMaterialListBreaks(() -> open(page, "故障 内容の花材の名前を読めない", detail, "order-detail-failed"));
    open(page, "見つからない 404", ORDERS + "?order=A-99999999", "order-not-found");
  }

  /** アドレスを開き、決めた印の部品と件数の文が見えるまで。 */
  private Void open(Page page, String operation, String address, String shown) {
    report.measureAfterFirst(
        operation,
        () -> {
          page.navigate(url(address));
          assertThat(page.getByTestId(shown).first()).isVisible();
        });
    return null;
  }

  /** 選んでから、入れ替えた部分と件数の文が見えて、待っている間の知らせが消えるまで。 */
  private void replace(Page page, String operation, Runnable choose) {
    ElementHandle before = page.querySelector("[data-part=orders]");
    report.measureAfterFirst(
        operation,
        () -> {
          choose.run();
          page.waitForFunction(
              "old => { const part = document.querySelector('[data-part=orders]');"
                  + " return part !== old && !part.hasAttribute('aria-busy'); }",
              before);
          assertThat(page.getByTestId("order-count")).isVisible();
        });
    assertThat(page.getByTestId("orders-replace-failed")).isHidden();
  }

  /** JavaScript を止めた画面で押してから、別のアドレスの S2 全体を読み込み終えるまで。 */
  private void reload(Page page, String operation, Runnable press) {
    String before = page.url();
    report.measureAfterFirst(
        operation,
        () -> {
          press.run();
          page.waitForURL(address -> !address.equals(before));
          page.waitForLoadState();
          assertThat(page.getByTestId("order-count")).isVisible();
        });
  }

  private static Locator pageLink(Page page, String text) {
    return page.getByTestId("order-page-link")
        .filter(new Locator.FilterOptions().setHasText(text))
        .first();
  }

  private void logIn(Page page, String name, String password) {
    page.navigate(url("/staff/login"));
    page.getByTestId("login-name").fill(name);
    page.getByTestId("login-password").fill(password);
    page.getByTestId("login-submit").click();
    page.waitForURL(url(ORDERS));
  }

  private String url(String path) {
    return "http://localhost:" + port + path;
  }

  /** 受注 1,000 件を入れ、内容を測る受注の番号を返す。 */
  private String insertData() {
    List<BouquetInput.Line> lines =
        IntStream.range(0, LINES)
            .mapToObj(line ->
                new BouquetInput.Line(
                    registerMaterial("S2 を測る花材 " + line + " " + UUID.randomUUID()), "3"))
            .toList();
    CatalogSaveResult<BouquetView> saved =
        catalog.registerBouquet(new BouquetInput("S2 を測る花束", "5500", lines, true));
    String bouquetId = ((CatalogSaveResult.Saved<BouquetView>) saved).item().bouquetId();
    List<String> numbers = new ArrayList<>();
    for (int number = 0; number < IN_SEVEN_DAYS + PAST + LATER; number++) {
      // 内訳ごとに 1 割を電話の受注にする（U8 の SC20、NFR2.23）
      numbers.add(place(bouquetId, shippingDate(number), PerfSeed.channel(number)));
    }
    // 内訳ごとに 1 割を取り消した受注にする（U9 の SC22、NFR2.25、PD41）
    PerfSeed.cancel(database, numbers);
    return numbers.getFirst();
  }

  /** PerfSeed と同じ振り分け。先に 7 日間、次に過ぎた 30 日間、残りは 7 日後から 22 日間。 */
  private LocalDate shippingDate(int number) {
    if (number < IN_SEVEN_DAYS) {
      return today.plusDays(number % 7);
    }
    if (number < IN_SEVEN_DAYS + PAST) {
      return today.minusDays(1 + number % STOCK_AGE_DAYS);
    }
    return today.plusDays(7 + number % 22);
  }

  /** 出荷日の 5 日前に注文したことにする。先の日なら、今注文したことにする（PerfSeed と同じ）。 */
  private String place(String bouquetId, LocalDate shippingDate, OrderChannel channel) {
    OffsetDateTime orderedAt =
        shippingDate.isBefore(today.plusDays(5))
            ? shippingDate.minusDays(5).atTime(now.toOffsetTime())
            : now;
    OrderInput input = FullInputs.order(bouquetId, shippingDate.plusDays(1).toString());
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
}
