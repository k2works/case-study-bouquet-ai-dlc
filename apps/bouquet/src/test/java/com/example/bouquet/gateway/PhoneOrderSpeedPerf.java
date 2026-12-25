package com.example.bouquet.gateway;

import static com.example.bouquet.gateway.EntryClient.hiddenFields;
import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.PerfReport;
import com.example.bouquet.bootstrap.PerfSeed;
import com.example.bouquet.ordering.FullInputs;
import com.example.bouquet.ordering.application.OrderCheckResult;
import com.example.bouquet.ordering.application.PlacementResult;
import com.example.bouquet.productcatalog.application.BouquetInput;
import com.example.bouquet.productcatalog.application.BouquetView;
import com.example.bouquet.productcatalog.application.CatalogSaveResult;
import com.example.bouquet.screen.Browsers;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Request;
import com.microsoft.playwright.options.Timing;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.util.HtmlUtils;

/**
 * S7 電話の注文の入力と受け付けの速さ（U8 の
 * PD34、PD36、NFR1.25、NFR1.26、NFR1.27、NFR1.28、NFR1.29）。故障を起こす部品は試験のアプリにしかないので、試験のアプリの上で測る。 答えが届くまでを
 * HTTP の呼び出しで測り、押してから見えて操作できるまでを Chrome の画面で測る（Q27）。ふだんの検査には入れず、bouquet:perf で動かす。
 */
@DisplayName("S7 電話の注文の速さ")
class PhoneOrderSpeedPerf extends EntryTestApp {

  /** 1 回目は数えないので、20 回を数えるには 21 回動かす。 */
  private static final int ROUNDS = 21;

  private static final double REQUIRED_RATIO = 19.0 / 20;
  private static final int MATERIALS = 100;
  private static final int BOUQUETS = 50;
  private static final int ORDERS = 1_000;
  private static final int LINES = 10;
  private static final String NEW = "/staff/phone-orders/new";
  private static final String CHECK = "/staff/phone-orders/check";
  private static final String EDIT = "/staff/phone-orders/edit";
  private static final String PLACE = "/staff/phone-orders/place";

  /** 画面での確かめの上限（NFR1.29）。 */
  private static final double CHECK_LIMIT_MILLIS = 200;

  private final PerfReport report = new PerfReport();
  private final LocalDate today = LocalDate.now(ZoneId.of("Asia/Tokyo"));

  @Test
  @DisplayName(
      "S7 を開く、確認、戻る、受け付け、受け付けたあとの S2 の答えごとに、20 回中 19 回以上が 2 秒以内。画面での確かめは Chrome と Edge で 20 回中 19 回以上が 0.2 秒以内")
  void answersWithinLimits() {
    String measured = insertData();
    String hidden = registerBouquet("隠す花束 " + UUID.randomUUID().toString().substring(0, 8), "5");
    database
        .sql("UPDATE bouquet SET listed = FALSE WHERE bouquet_id = :id")
        .param("id", hidden)
        .update();
    String staffName = "phone-speed-" + UUID.randomUUID().toString().substring(0, 8);
    String password = registerStaff(staffName);
    EntryClient client = newClient();
    assertThat(client.login(staffName, password).statusCode()).isEqualTo(303);
    for (int round = 0; round < ROUNDS; round++) {
      new Round(client, measured, hidden).run();
    }
    List<String> versions = new ArrayList<>();
    measureScreens(staffName, password, measured);
    List<String> slowChecks = new ArrayList<>();
    for (String channel : List.of("chrome", "msedge")) {
      slowChecks.addAll(measureScreenChecks(channel, staffName, password, versions));
    }
    report.note(
        "データ：花材 %d 種類、「出す」の花束 %d 種類（測る花束は構成 %d 行）、上限いっぱいの受注 %d 件（うち電話 %d 件、取り消した受注 %d 件）"
            .formatted(
                MATERIALS,
                BOUQUETS,
                LINES,
                ORDERS,
                ORDERS / PerfSeed.PHONE_EVERY,
                ORDERS / PerfSeed.PHONE_EVERY));
    report.note("「画面 受け付け 取り消した受注の送り直し」は、受け付けた受注を別のページで取り消してから、元のページで戻って押し直し、知らせに操作の場所が移るまで");
    report.note("名前が「画面」で始まる操作は、Chrome（幅 1,280）で押してから、結果が見えて操作できるまで（知らせと文は、操作の場所が移るまで）");
    report.note(
        "「画面 受け付け placed 区間」は、Playwright の要求の時刻（request.timing()）で測った、確定の POST の 303 の答えまでと、たどった S2 の 200 の答えまで（PD34）");
    report.note("ほかの操作は、要求を送ってから答えが届くまで（試験のアプリの上で、HTTP の呼び出しで測る）");
    report.note("HTTP の受け付け placed は、303 の答えまでと、移った先の S2 の答えまでを分けて測った");
    report.note("ブラウザー：" + String.join("、", versions));
    report.write("phone-order.md", "S7 電話の注文の速さ（PD34、PD36、NFR1.25 から NFR1.29）");

    assertThat(report.slowerThan(REQUIRED_RATIO)).isEmpty();
    assertThat(slowChecks).isEmpty();
  }

  /** 花材 100 種類、「出す」の花束 50 種類（1 つは構成 10 行）、上限いっぱいの受注 1,000 件（うち電話 100 件）。測る花束の番号を返す。 */
  private String insertData() {
    List<BouquetInput.Line> lines =
        IntStream.range(0, LINES)
            .mapToObj(line ->
                new BouquetInput.Line(
                    registerMaterial("S7 を測る花材 " + line + " " + UUID.randomUUID()), "3"))
            .toList();
    CatalogSaveResult<BouquetView> saved =
        catalog.registerBouquet(new BouquetInput("S7 を測る構成 10 行の花束", "5500", lines, true));
    String measured = ((CatalogSaveResult.Saved<BouquetView>) saved).item().bouquetId();
    // registerBouquet は花束ごとに花材を 1 種類登録する
    for (int number = 1; number < BOUQUETS; number++) {
      registerBouquet("架空の花束 " + number + " " + UUID.randomUUID().toString().substring(0, 8), "3");
    }
    for (int number = LINES + BOUQUETS - 1; number < MATERIALS; number++) {
      registerMaterial("架空の花材 " + number + " " + UUID.randomUUID());
    }
    OffsetDateTime now = OffsetDateTime.now(ZoneId.of("Asia/Tokyo"));
    List<String> numbers = new ArrayList<>();
    for (int number = 0; number < ORDERS; number++) {
      var input = FullInputs.order(measured, today.plusDays(3 + number % 20).toString());
      var checked = ordering.checkOrder(input, now);
      assertThat(checked).isInstanceOf(OrderCheckResult.Ok.class);
      PlacementResult placed =
          ordering.placeOrder(
              input,
              ((OrderCheckResult.Ok) checked).quote(),
              UUID.randomUUID().toString(),
              PerfSeed.channel(number),
              now);
      assertThat(placed).isInstanceOf(PlacementResult.Placed.class);
      numbers.add(((PlacementResult.Placed) placed).orderNumber());
    }
    // 1 割を取り消した受注にする（U9 の PD41）
    PerfSeed.cancel(database, numbers);
    return measured;
  }

  /** 1 回分の測り。開く、確認、戻る、受け付け、受け付けたあとの S2 の順。 */
  private final class Round {

    private final EntryClient client;
    private final String measured;
    private final String hidden;

    private Round(EntryClient client, String measured, String hidden) {
      this.client = client;
      this.measured = measured;
      this.hidden = hidden;
    }

    private void run() {
      measure("S7 を開く 花束 50 種類", () -> client.get(NEW), 200);
      measure("S7 を開く 花束 0 件", () -> whileNothingListed(() -> client.get(NEW)), 200);
      measure("S7 を開く 花束を読めない", () -> whileBouquetListBreaks(() -> client.get(NEW)), 500);
      Map<String, String> full = fullFields(hiddenFields(client.get(NEW).body()));

      HttpResponse<String> confirmation = measure("確認 ok", () -> client.post(CHECK, full), 200);
      measure("確認 9 つの欄の誤り", () -> client.post(CHECK, wrongFields(full)), 200);
      Map<String, String> noBouquet = new LinkedHashMap<>(full);
      noBouquet.put("bouquetId", "");
      measure("確認 花束を選んでいない", () -> client.post(CHECK, noBouquet), 200);
      Map<String, String> hiddenBouquet = new LinkedHashMap<>(full);
      hiddenBouquet.put("bouquetId", hidden);
      measure("確認 notOrderable", () -> client.post(CHECK, hiddenBouquet), 409);
      measure("確認 故障", () -> whileBouquetReadingBreaks(() -> client.post(CHECK, full)), 500);

      // 構成の行は同じ名前の見えない欄が並ぶので、確認の画面のフォームの見えない欄をそのまま送る
      String place = formOf(confirmation.body(), PLACE);
      String edit = formOf(confirmation.body(), EDIT);
      measure("戻る操作 入力に戻って直す", () -> back(edit, "edit"), 200);
      measure("戻る操作 届け日を選び直す", () -> back(edit, "chooseDeliveryDate"), 200);
      measure("戻る操作 開けなかった", () -> whileBouquetListBreaks(() -> back(edit, "edit")), 500);

      measurePlacing(place);
      measureUnreadable(place);
    }

    /** 受け付けの 7 つの結果。placed は 303 までと S2 までを分ける。 */
    private void measurePlacing(String place) {
      String placed = fresh(place);
      HttpResponse<String> moved = measure("受け付け placed（303 の答えまで）", () -> post(placed), 303);
      String location = moved.headers().firstValue("Location").orElseThrow();
      measure("受け付け placed（移った先の S2 の答えまで）", () -> client.get(location), 200);
      measure("受け付け resent", () -> post(placed), 303);
      measure("受け付け quoteChanged", () -> post(withValue(fresh(place), "price", "1")), 409);
      measure("受け付け notOrderable", () -> post(withValue(fresh(place), "bouquetId", hidden)), 409);
      String late = withValue(fresh(place), "deliveryDate", today.plusDays(1).toString());
      measure("受け付け deliveryDateOutOfRange", () -> post(late), 409);
      measure(
          "受け付け invalidInput", () -> post(withValue(fresh(place), "recipientPhone", "123")), 409);
      measure("受け付け 保存できなかった", () -> whileOrderSavingBreaks(() -> post(fresh(place))), 500);
    }

    /** 受け付けたあとに、一覧か内容を読めない 2 つの場合。どの回も受注が 1 件ずつ増える。 */
    private void measureUnreadable(String place) {
      int before = orders();
      measure(
          "受け付けたあと 一覧を読めない", () -> whileOrderListBreaks(() -> followed(post(fresh(place)))), 500);
      assertThat(orders()).as("一覧を読めなくても 1 件受け付けている").isEqualTo(before + 1);
      measure(
          "受け付けたあと 内容を読めない",
          () -> whileOrderReadingBreaks(() -> followed(post(fresh(place)))),
          500);
      assertThat(orders()).as("内容を読めなくても 1 件受け付けている").isEqualTo(before + 2);
    }

    private HttpResponse<String> post(String form) {
      return client.sendBack(form, PLACE, Map.of());
    }

    /** ボタンの purpose は見えない欄ではないので、送るときに足す。 */
    private HttpResponse<String> back(String form, String purpose) {
      return client.sendBack(form, EDIT, Map.of("purpose", purpose));
    }

    /** 受け付けの 303 のあと、移る先の S2 を開く。 */
    private HttpResponse<String> followed(HttpResponse<String> moved) {
      assertThat(moved.statusCode()).isEqualTo(303);
      return client.get(moved.headers().firstValue("Location").orElseThrow());
    }

    private Map<String, String> withToken(Map<String, String> fields) {
      Map<String, String> sent = new LinkedHashMap<>(fields);
      sent.put("_csrf", client.csrf(NEW));
      return sent;
    }

    private Map<String, String> fullFields(Map<String, String> hiddenValues) {
      Map<String, String> sent = withToken(hiddenValues);
      sent.put("bouquetId", measured);
      sent.put("deliveryDate", today.plusDays(3).toString());
      sent.put("recipientName", FullInputs.NAME);
      sent.put("recipientAddress", FullInputs.LINES);
      sent.put("recipientPhone", FullInputs.PHONE);
      sent.put("message", FullInputs.LINES);
      sent.put("customerName", FullInputs.NAME);
      sent.put("customerPhone", FullInputs.PHONE);
      sent.put("customerEmail", FullInputs.EMAIL);
      return sent;
    }
  }

  /** 9 つの欄のすべてが誤り。 */
  private static Map<String, String> wrongFields(Map<String, String> full) {
    Map<String, String> sent = new LinkedHashMap<>(full);
    sent.put("bouquetId", "");
    sent.put("deliveryDate", "");
    sent.put("recipientName", FullInputs.NAME + "あ");
    sent.put("recipientAddress", FullInputs.LINES + "あ");
    sent.put("recipientPhone", "123");
    sent.put("message", FullInputs.LINES + "あ");
    sent.put("customerName", "");
    sent.put("customerPhone", "123");
    sent.put("customerEmail", "mihon@@example.com");
    return sent;
  }

  /** 確認の画面の 2 つのフォームのうち、決めた送り先のフォーム。 */
  private static String formOf(String page, String action) {
    Matcher form =
        Pattern.compile("(?s)<form[^>]*action=\"" + Pattern.quote(action) + "\".*?</form>")
            .matcher(page);
    assertThat(form.find()).as(action + " のフォーム").isTrue();
    return form.group();
  }

  /** 見えない欄の最初の 1 つの値を替える。 */
  private static String withValue(String form, String name, String value) {
    return Pattern.compile("name=\"" + name + "\" value=\"[^\"]*\"")
        .matcher(form)
        .replaceFirst(
            Matcher.quoteReplacement(
                "name=\"" + name + "\" value=\"" + HtmlUtils.htmlEscape(value) + "\""));
  }

  /** 新しい送信の印にした写し。受け付けは印ごとに 1 回だけなので、回ごとに替える。 */
  private static String fresh(String form) {
    byte[] key = new byte[16];
    ThreadLocalRandom.current().nextBytes(key);
    return withValue(form, "submissionKey", HexFormat.of().formatHex(key));
  }

  private int orders() {
    return database.sql("SELECT COUNT(*) FROM orders").query(Integer.class).single();
  }

  /** Chrome の画面で、押してから結果が見えて操作できるまでを測る（NFR1.25 から NFR1.28、PD34、Q27）。 */
  private void measureScreens(String staffName, String password, String measured) {
    try (Browsers browsers = Browsers.open("chrome")) {
      // 取り消した受注の送り直しで、同じ文脈に別のページを開くため、文脈から作る（U9）
      Page page = browsers.newContext(1280).newPage();
      List<Request> finished = new ArrayList<>();
      page.onRequestFinished(finished::add);
      page.navigate(url("/staff/login"));
      page.getByTestId("login-name").fill(staffName);
      page.getByTestId("login-password").fill(password);
      page.getByTestId("login-submit").click();
      page.waitForURL("**/staff/orders**");
      ScreenRound round = new ScreenRound(page, measured, finished);
      for (int count = 0; count < ROUNDS; count++) {
        round.run();
      }
    }
  }

  /** Chrome の画面での 1 回分の測り。S7 を開く、確認、戻る、受け付け、受け付けたあとに読めない場合の順。 */
  private final class ScreenRound {

    private final Page page;
    private final String measured;
    private final List<Request> finished;

    private ScreenRound(Page page, String measured, List<Request> finished) {
      this.page = page;
      this.measured = measured;
      this.finished = finished;
    }

    private void run() {
      measureOpening();
      measureChecks();
      measureBacks();
      measurePlaced();
      measureCancelledResend();
      measureRefusals();
      measureUnreadable();
    }

    /**
     * 元のページで受け付け、同じ文脈の別のページでその受注を取り消し、元のページで「戻る」を押して確認の画面に戻り、押し直す（U9 の NFR1.33、BR45.8、RD68）。
     * 知らせが見えて操作の場所が移るまでを測り、受注の数が変わらないことを数える。
     */
    private void measureCancelledResend() {
      confirm();
      page.getByTestId("phone-order-place").click();
      assertThat(noticeFocused()).isVisible();
      Matcher placed = Pattern.compile("order=(A-[0-9]+)").matcher(page.url());
      assertThat(placed.find()).as("移った先のアドレスに受注番号がある").isTrue();
      Page other = page.context().newPage();
      try {
        other.navigate(url("/staff/orders?order=" + placed.group(1)));
        other.getByTestId("order-cancel").click();
        other.getByTestId("cancel-confirm").click();
        assertThat(other.getByTestId("order-cancel-state")).hasText("この受注は取り消しました");
      } finally {
        other.close();
      }
      page.bringToFront();
      page.goBack();
      assertThat(page.getByTestId("phone-order-contents")).isVisible();
      int before = orders();
      timed("画面 受け付け 取り消した受注の送り直し", "phone-order-place", noticeFocused());
      assertThat(page.getByTestId("phone-order-notice")).containsText("は取り消されています");
      assertThat(orders()).as("取り消した受注を送り直しても、受注は増えない").isEqualTo(before);
    }

    /** S2 の「電話の注文を入力する」から、S7 の主な内容が見えるまで（NFR1.25）。 */
    private void measureOpening() {
      openFrom("画面 S7 を開く 花束 50 種類", "phone-order-bouquet");
      whileNothingListed(() -> openFrom("画面 S7 を開く 花束 0 件", "no-bouquets"));
      whileBouquetListBreaks(() -> openFrom("画面 S7 を開く 花束を読めない", "save-problem"));
    }

    /** 「内容を確認する」から、確認の画面か、誤りか故障を示した入力の画面が見えるまで（NFR1.25）。 */
    private void measureChecks() {
      fillEntry();
      timed("画面 確認 ok", "phone-order-confirm", page.getByTestId("phone-order-contents"));
      fillEntry();
      whileUnlisted(() -> timed("画面 確認 notOrderable", "phone-order-confirm", errorList()));
      fillEntry();
      whileBouquetReadingBreaks(
          () -> timed("画面 確認 故障", "phone-order-confirm", page.getByTestId("save-problem")));
    }

    /** 「入力に戻って直す」から、入力の画面か「入力の画面を開けませんでした」が見えるまで（NFR1.27）。 */
    private void measureBacks() {
      confirm();
      timed("画面 戻る 入力に戻って直す", "phone-order-edit", page.getByTestId("phone-order-confirm"));
      confirm();
      whileBouquetListBreaks(
          () -> timed("画面 戻る 開けなかった", "phone-order-edit", page.getByTestId("save-problem")));
    }

    /** placed は、知らせが見えて操作の場所が移るまでと、要求の時刻の 2 つの区間。resent は、戻って押し直す（NFR1.26、PD34）。 */
    private void measurePlaced() {
      confirm();
      finished.clear();
      timed("画面 受け付け placed（知らせに操作の場所が移るまで）", "phone-order-place", noticeFocused());
      recordSegments();
      page.goBack();
      assertThat(page.getByTestId("phone-order-contents")).isVisible();
      timed("画面 受け付け resent", "phone-order-place", noticeFocused());
    }

    /** 受け付けの断りと故障。届け日が範囲の外のときは、続けて「届け日を選び直す」も測る（NFR1.26、NFR1.27）。 */
    private void measureRefusals() {
      confirm();
      whilePriceChanged(() ->
          timed(
              "画面 受け付け quoteChanged",
              "phone-order-place",
              page.getByTestId("phone-order-changes")));
      confirm();
      whileUnlisted(() -> timed("画面 受け付け notOrderable", "phone-order-place", errorList()));
      confirm();
      changeSent("deliveryDate", today.plusDays(1).toString());
      timed(
          "画面 受け付け deliveryDateOutOfRange",
          "phone-order-place",
          page.getByTestId("phone-order-choose-date"));
      timed("画面 戻る 届け日を選び直す", "phone-order-choose-date", page.getByTestId("phone-order-confirm"));
      confirm();
      changeSent("recipientPhone", "123");
      timed("画面 受け付け invalidInput", "phone-order-place", errorList());
      confirm();
      whileOrderSavingBreaks(
          () -> timed("画面 受け付け 保存できなかった", "phone-order-place", page.getByTestId("save-problem")));
    }

    /** 受け付けたあとに S2 が一覧か内容を読めないときの、「受け付けています」の知らせ（NFR1.28）。どの回も受注が 1 件ずつ増える。 */
    private void measureUnreadable() {
      int before = orders();
      confirm();
      whileOrderListBreaks(() -> timed("画面 受け付けたあと 一覧を読めない", "phone-order-place", noticeFocused()));
      confirm();
      whileOrderReadingBreaks(
          () -> timed("画面 受け付けたあと 内容を読めない", "phone-order-place", noticeFocused()));
      assertThat(orders()).as("読めなくても 1 件ずつ受け付けている").isEqualTo(before + 2);
    }

    private Void openFrom(String operation, String shown) {
      page.navigate(url("/staff/orders"));
      return timed(operation, "phone-order-new", page.getByTestId(shown));
    }

    /** 押してから、決めた部品が見えるまでを測る。 */
    private Void timed(String operation, String button, Locator shown) {
      report.measureAfterFirst(
          operation,
          () -> {
            page.getByTestId(button).click();
            assertThat(shown).isVisible();
          });
      return null;
    }

    /** 知らせが見えて、操作の場所が知らせに移ったこと。 */
    private Locator noticeFocused() {
      return page.locator("[data-testid=phone-order-notice]:focus");
    }

    private Locator errorList() {
      return page.getByTestId("error-list");
    }

    /** S7 を開き、測る花束と上限いっぱいの入力を入れる。 */
    private void fillEntry() {
      page.navigate(url(NEW));
      page.getByTestId("phone-order-bouquet").selectOption(measured);
      page.getByTestId("delivery-date").selectOption(today.plusDays(3).toString());
      page.getByTestId("recipient-name").fill(FullInputs.NAME);
      page.getByTestId("recipient-address").fill(FullInputs.LINES);
      page.getByTestId("recipient-phone").fill(FullInputs.PHONE);
      page.getByTestId("message").fill(FullInputs.LINES);
      page.getByTestId("customer-name").fill(FullInputs.NAME);
      page.getByTestId("customer-phone").fill(FullInputs.PHONE);
      page.getByTestId("customer-email").fill(FullInputs.EMAIL);
    }

    /** 新しい S7 から確認の画面まで進む。受け付けごとに新しい送り直しの印になる。 */
    private void confirm() {
      fillEntry();
      page.getByTestId("phone-order-confirm").click();
      assertThat(page.getByTestId("phone-order-contents")).isVisible();
    }

    /** 確認の画面の受け付けのフォームの、見えない欄の値を替える。 */
    private void changeSent(String name, String value) {
      page.evaluate(
          "([name, value]) => { document.querySelector("
              + "'form[action$=\"/staff/phone-orders/place\"] input[name=\"' + name + '\"]').value = value; }",
          List.of(name, value));
    }

    /** placed の 303 の答えまでと、たどった S2 の答えまでを、要求の時刻で足す（PD34）。 */
    private void recordSegments() {
      Request shown =
          finished.stream()
              .filter(request -> request.redirectedFrom() != null)
              .filter(request -> request.url().contains("/staff/orders"))
              .reduce((first, second) -> second)
              .orElseThrow();
      report.recordAfterFirst(
          "画面 受け付け placed 区間：確定の 303 の答えまで", millis(shown.redirectedFrom().timing()));
      report.recordAfterFirst("画面 受け付け placed 区間：S2 の 200 の答えまで", millis(shown.timing()));
    }

    private <T> T whileUnlisted(Supplier<T> operation) {
      setListed(false);
      try {
        return operation.get();
      } finally {
        setListed(true);
      }
    }

    private void setListed(boolean listed) {
      database
          .sql("UPDATE bouquet SET listed = :listed WHERE bouquet_id = :id")
          .param("listed", listed)
          .param("id", measured)
          .update();
    }

    private <T> T whilePriceChanged(Supplier<T> operation) {
      setPrice(6_000);
      try {
        return operation.get();
      } finally {
        setPrice(5_500);
      }
    }

    private void setPrice(int price) {
      database
          .sql("UPDATE bouquet SET price = :price WHERE bouquet_id = :id")
          .param("price", price)
          .param("id", measured)
          .update();
    }
  }

  /** 要求を送ってから、答えを受け取り終えるまで。 */
  private static Duration millis(Timing timing) {
    return Duration.ofNanos(Math.round(timing.responseEnd * 1_000_000));
  }

  private String url(String path) {
    return "http://localhost:" + port + path;
  }

  /** 画面での確かめを、ページの中の時刻で測る。上限を超えた回が多ければ、その操作の名前を返す。 */
  private List<String> measureScreenChecks(
      String channel, String staffName, String password, List<String> versions) {
    List<Double> submits = new ArrayList<>();
    List<Double> leaves = new ArrayList<>();
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = browsers.newPage(1280);
      versions.add(channel + " " + page.context().browser().version());
      page.navigate("http://localhost:" + port + "/staff/login");
      page.getByTestId("login-name").fill(staffName);
      page.getByTestId("login-password").fill(password);
      page.getByTestId("login-submit").click();
      page.waitForURL("**/staff/orders**");
      for (int round = 0; round < ROUNDS; round++) {
        page.navigate("http://localhost:" + port + NEW);
        page.getByTestId("recipient-name").fill(FullInputs.NAME);
        page.getByTestId("recipient-address").fill(FullInputs.LINES);
        page.getByTestId("recipient-phone").fill(FullInputs.PHONE);
        page.getByTestId("message").fill(FullInputs.LINES);
        page.getByTestId("customer-name").fill(FullInputs.NAME);
        page.getByTestId("customer-phone").fill(FullInputs.PHONE);
        page.getByTestId("customer-email").fill(FullInputs.EMAIL);
        page.locator("#deliveryDate").selectOption(new String[] {today.plusDays(3).toString()});
        Object times =
            page.evaluate(
                """
                async () => {
                  const shown = () => new Promise((resolve) => requestAnimationFrame(() => resolve()));
                  let start = performance.now();
                  document.querySelector('[data-testid=phone-order-confirm]').click();
                  await shown();
                  const submit = performance.now() - start;
                  // 花束だけを選ばずに押したので、誤りの一覧が出て、画面は移らない
                  const listed = document.querySelector('[data-testid=error-list]') !== null;
                  const bouquet = document.querySelector('[data-testid=phone-order-bouquet]');
                  bouquet.focus();
                  bouquet.selectedIndex = 1;
                  start = performance.now();
                  bouquet.blur();
                  await shown();
                  const leave = performance.now() - start;
                  const cleared = document.getElementById('bouquetId-error') === null;
                  return [submit, leave, listed && cleared];
                }
                """);
        List<?> pair = (List<?>) times;
        assertThat(pair.get(2)).as(channel + " 誤りの一覧が出て、直すと消える").isEqualTo(true);
        if (round > 0) {
          submits.add(((Number) pair.get(0)).doubleValue());
          leaves.add(((Number) pair.get(1)).doubleValue());
        }
      }
    }
    report.note(
        "%s 画面での確かめ：花束を選ばずに押して一覧が見えるまで 最大 %.1f ms、選んで離れて文が消えるまで 最大 %.1f ms（20 回）"
            .formatted(channel, max(submits), max(leaves)));
    List<String> slow = new ArrayList<>();
    if (within(submits) < REQUIRED_RATIO * submits.size()) {
      slow.add(channel + " 押したとき");
    }
    if (within(leaves) < REQUIRED_RATIO * leaves.size()) {
      slow.add(channel + " 離れたとき");
    }
    return slow;
  }

  private HttpResponse<String> measure(
      String operation, Supplier<HttpResponse<String>> action, int status) {
    AtomicReference<HttpResponse<String>> answer = new AtomicReference<>();
    report.measureAfterFirst(operation, () -> answer.set(action.get()));
    assertThat(answer.get().statusCode()).as(operation).isEqualTo(status);
    return answer.get();
  }

  private <T> T whileNothingListed(Supplier<T> operation) {
    List<String> listed =
        database.sql("SELECT bouquet_id FROM bouquet WHERE listed").query(String.class).list();
    database.sql("UPDATE bouquet SET listed = FALSE").update();
    try {
      return operation.get();
    } finally {
      database
          .sql("UPDATE bouquet SET listed = TRUE WHERE bouquet_id IN (:ids)")
          .param("ids", listed)
          .update();
    }
  }

  private static double max(List<Double> times) {
    return times.stream().mapToDouble(Double::doubleValue).max().orElse(0);
  }

  private static long within(List<Double> times) {
    return times.stream().filter(time -> time <= CHECK_LIMIT_MILLIS).count();
  }
}
