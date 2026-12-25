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
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Request;
import com.microsoft.playwright.options.Timing;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * S2 の受注の取り消しの速さ（U9 の PD37 から PD41、NFR1.30 から NFR1.32）。故障を起こす部品は試験のアプリにしかないので、試験のアプリの上で、 Playwright
 * で押す直前から、結果が見えて RD75 の移す先に操作の場所が移るまでを測る（Q8）。ふだんの検査には入れず、bouquet:perf で動かす。
 *
 * <p>データは PerfSeed と同じ内訳の受注 1,000 件（うち取り消した受注 100 件、電話 100 件）と、取り消す受け付けた受注（出荷日が明後日、必要な花材が 10
 * 行）を、回の数より多く入れる。
 */
@DisplayName("S2 の受注の取り消しの速さ")
class OrderCancelSpeedPerf extends EntryTestApp {

  /** 1 回目は数えないので、20 回を数えるには 21 回動かす。 */
  private static final int ROUNDS = 21;

  private static final double REQUIRED_RATIO = 19.0 / 20;
  private static final int LINES = 10;
  private static final String ORDERS = "/staff/orders";

  /** 1 回に使う受け付けた受注の数。取り消した（すでに取り消されていた、と共用）、移った先の一覧と内容を読めない、の 3 件。 */
  private static final int FRESH_PER_ROUND = 3;

  /** 確かめ 4、取り消し 5（見つからないの 2 通りを含む）、故障 6（書き込みの 2 通りを含む）、区間 2。 */
  private static final int ITEMS = 17;

  private final PerfReport report = new PerfReport();
  private final OffsetDateTime now = OffsetDateTime.now(ZoneId.of("Asia/Tokyo"));
  private final LocalDate today = now.toLocalDate();
  private final Deque<String> fresh = new ArrayDeque<>();
  private final List<Request> finished = new ArrayList<>();

  /** 出荷日が今日の受注（期限を過ぎた）。 */
  private String onTheDay;

  /** 取り消した受注。 */
  private String cancelled;

  /** 書き込みの故障で使う、受け付けたままの受注。 */
  private String kept;

  /** 取り消す受注の出荷日。 */
  private String shipping;

  @Test
  @DisplayName(
      "確かめの 4 つの結果、取り消しの 4 つの結果と見つからないの 2 通り、故障の 5 つの場合が、どれも 20 回中 19 回以上 2 秒以内に見えて操作の場所が移る（NFR1.30 から NFR1.32）")
  void cancelsWithinTwoSeconds() {
    insertData();
    String name = "cancel-speed-" + UUID.randomUUID().toString().substring(0, 8);
    String password = registerStaff(name);
    String version;
    try (Browsers browsers = Browsers.open("chrome")) {
      BrowserContext context = browsers.newContext(1280);
      Page page = context.newPage();
      Page second = context.newPage();
      version = page.context().browser().version();
      logIn(page, name, password);
      page.onRequestFinished(finished::add);
      for (int round = 0; round < ROUNDS; round++) {
        measureChecks(page);
        measureCancels(page, second);
        measureFaults(page);
      }
    }
    assertThat(statusOf(kept)).as("書き込みの故障のあとも、受け付けた状態のまま").isEqualTo("accepted");
    report.note(
        "データ：構成 %d 行の花束で、上限いっぱいの入力の受注 1,000 件（PerfSeed と同じ内訳。電話 100 件、取り消した受注 100 件）と、取り消す受け付けた受注 %d 件（出荷日は明後日）"
            .formatted(LINES, ROUNDS * FRESH_PER_ROUND + 1));
    report.note(
        "時間は、Playwright で、押す直前から、結果が見えて RD75 の移す先に操作の場所が移るまで（Chrome " + version + "、幅 1,280）");
    report.note(
        "「区間」は、Playwright の要求の時刻（request.timing()）で測った、取り消しの POST の 303 の答えまでと、たどった S2 の 200 の答えまで（PD39）");
    report.write("order-cancel.md", "S2 の受注の取り消しの速さ（PD37 から PD41、NFR1.30 から NFR1.32）");

    assertThat(report.times()).hasSize(ITEMS);
    assertThat(report.times().values()).allMatch(times -> times.size() == ROUNDS - 1);
    assertThat(report.slowerThan(REQUIRED_RATIO)).isEmpty();
  }

  /** 「この受注を取り消す」の 4 つの結果（NFR1.30）。今日以降の 1 ページ目で、選んだ受注の内容を開いた状態から押す。 */
  private void measureChecks(Page page) {
    String number = fresh.peek();
    open(page, number);
    timed(page, "確かめ 窓を開く", () -> page.getByTestId("order-cancel").click(), "cancel-back");
    check(page, number, onTheDay, "確かめ 期限を過ぎていた", "order-cancel-state");
    check(page, number, cancelled, "確かめ 取り消してあった", "order-cancel-state");
    check(page, number, "A-99999999", "確かめ 見つからない", "order-not-found");
  }

  /**
   * 「はい、取り消す」の 4 つの結果と、見つからないの 2 通り（NFR1.31）。取り消した、は回ごとに別の受注を使い、すでに取り消されていた、は 2
   * つのページで同じ受注の窓を開いて起こす（RD70）。
   */
  private void measureCancels(Page page, Page second) {
    String number = fresh.pop();
    for (Page opened : List.of(page, second)) {
      openDialog(opened, number);
    }
    finished.clear();
    timed(page, "取り消し 取り消した", () -> page.getByTestId("cancel-confirm").click(), "cancel-notice");
    recordSegments();
    second.bringToFront();
    timed(
        second,
        "取り消し すでに取り消されていた",
        () -> second.getByTestId("cancel-confirm").click(),
        "cancel-notice");
    page.bringToFront();
    confirm(page, onTheDay, "取り消し 期限を過ぎていた", "cancel-notice");
    confirm(page, "A-99999999", "取り消し 見つからない（形は正しい）", "order-not-found");
    confirm(page, "A-12", "取り消し 見つからない（受注番号を読めない）", "cancel-notice");
  }

  /** 故障の 5 つの場合（NFR1.32）。書き込みの故障は、更新と、0 件のあとの読み直し（すでに取り消した受注で起こす）の 2 通り。 */
  private void measureFaults(Page page) {
    String number = fresh.peek();
    open(page, number);
    whileOrderListBreaks(() ->
        timed(
            page,
            "故障 確かめで一覧を読めない",
            () -> page.getByTestId("order-cancel").click(),
            "orders-failed"));
    open(page, number);
    whileOrderReadingBreaks(() ->
        timed(
            page,
            "故障 確かめで内容を読めない",
            () -> page.getByTestId("order-cancel").click(),
            "order-detail-failed"));
    openDialog(page, kept);
    whileOrderCancelBreaks(() ->
        timed(
            page,
            "故障 書き込みができない（更新）",
            () -> page.getByTestId("cancel-confirm").click(),
            "cancel-notice"));
    openDialog(page, kept);
    changeSent(page, cancelled);
    whileOrderStateBreaks(() ->
        timed(
            page,
            "故障 書き込みができない（読み直し）",
            () -> page.getByTestId("cancel-confirm").click(),
            "cancel-notice"));
    openDialog(page, fresh.pop());
    whileOrderListBreaks(() ->
        timed(
            page,
            "故障 取り消したあと一覧を読めない",
            () -> page.getByTestId("cancel-confirm").click(),
            "cancel-notice"));
    openDialog(page, fresh.pop());
    whileOrderReadingBreaks(() ->
        timed(
            page,
            "故障 取り消したあと内容を読めない",
            () -> page.getByTestId("cancel-confirm").click(),
            "cancel-notice"));
  }

  /** 開いた受注のフォームの受注番号を書き換えてから「この受注を取り消す」を押す。 */
  private void check(Page page, String opened, String sent, String operation, String focused) {
    open(page, opened);
    changeSent(page, sent);
    timed(page, operation, () -> page.getByTestId("order-cancel").click(), focused);
  }

  /** 開いた受注の窓のフォームの受注番号を書き換えてから「はい、取り消す」を押す。 */
  private void confirm(Page page, String sent, String operation, String focused) {
    openDialog(page, fresh.peek());
    changeSent(page, sent);
    timed(page, operation, () -> page.getByTestId("cancel-confirm").click(), focused);
  }

  /** 押してから、決めた要素が見えて、そこに操作の場所が移るまで。 */
  private Void timed(Page page, String operation, Runnable press, String focused) {
    report.measureAfterFirst(
        operation,
        () -> {
          press.run();
          assertThat(page.locator("[data-testid=" + focused + "]:focus")).isVisible();
        });
    return null;
  }

  private void open(Page page, String number) {
    page.navigate(url(ORDERS + "?order=" + number));
    assertThat(page.getByTestId("order-detail")).isVisible();
  }

  private void openDialog(Page page, String number) {
    page.navigate(url(ORDERS + "?shippingDate=" + shipping + "&order=" + number));
    page.getByTestId("order-cancel").click();
    assertThat(page.getByTestId("cancel-dialog")).isVisible();
  }

  private static void changeSent(Page page, String number) {
    page.evaluate(
        "value => document.querySelector('[data-testid=order-cancel-form] input[name=order]').value"
            + " = value",
        number);
  }

  /** 取り消した、の 303 の答えまでと、たどった S2 の答えまでを、要求の時刻で足す（PD39）。 */
  private void recordSegments() {
    Request shown =
        finished.stream()
            .filter(request -> request.redirectedFrom() != null)
            .filter(request -> request.url().contains(ORDERS))
            .reduce((first, second) -> second)
            .orElseThrow();
    report.recordAfterFirst("区間 取り消しの 303 の答えまで", millis(shown.redirectedFrom().timing()));
    report.recordAfterFirst("区間 S2 の 200 の答えまで", millis(shown.timing()));
  }

  private static Duration millis(Timing timing) {
    return Duration.ofNanos(Math.round(timing.responseEnd * 1_000_000));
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

  private String statusOf(String number) {
    return database
        .sql("SELECT status FROM orders WHERE order_number = :number")
        .param("number", number)
        .query(String.class)
        .single();
  }

  /** PerfSeed と同じ内訳の受注 1,000 件と、取り消す受け付けた受注を入れる。 */
  private void insertData() {
    List<BouquetInput.Line> lines =
        IntStream.range(0, LINES)
            .mapToObj(line ->
                new BouquetInput.Line(
                    registerMaterial("取り消しを測る花材 " + line + " " + UUID.randomUUID()), "3"))
            .toList();
    CatalogSaveResult<BouquetView> saved =
        catalog.registerBouquet(new BouquetInput("取り消しを測る花束", "5500", lines, true));
    String bouquetId = ((CatalogSaveResult.Saved<BouquetView>) saved).item().bouquetId();
    List<String> numbers = new ArrayList<>();
    for (int number = 0; number < PerfSeed.ORDERS; number++) {
      numbers.add(place(bouquetId, PerfSeed.shippingDate(number, today), PerfSeed.channel(number)));
    }
    PerfSeed.cancel(database, numbers);
    // 5 番目は今日から 5 日後に出荷する取り消した受注、7 番目は今日に出荷する受け付けた受注（PerfSeed の内訳）
    cancelled = numbers.get(5);
    onTheDay = numbers.get(7);
    shipping = today.plusDays(2).toString();
    kept = place(bouquetId, today.plusDays(2), OrderChannel.WEB);
    for (int count = 0; count < ROUNDS * FRESH_PER_ROUND; count++) {
      fresh.add(place(bouquetId, today.plusDays(2), OrderChannel.WEB));
    }
  }

  /** 出荷日の 5 日前に注文したことにする。先の日なら、今注文したことにする（PerfSeed と同じ）。入力は上限いっぱい。 */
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
