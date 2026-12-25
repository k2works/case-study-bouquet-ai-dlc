package com.example.bouquet.gateway;

import static com.example.bouquet.gateway.EntryClient.csrfIn;
import static com.example.bouquet.gateway.EntryClient.hiddenFields;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.PerfReport;
import com.example.bouquet.ordering.FullInputs;
import com.example.bouquet.ordering.application.OrderChannel;
import com.example.bouquet.ordering.application.OrderCheckResult;
import com.example.bouquet.productcatalog.application.BouquetInput;
import com.example.bouquet.productcatalog.application.BouquetView;
import com.example.bouquet.productcatalog.application.CatalogSaveResult;
import com.example.bouquet.screen.Browsers;
import com.microsoft.playwright.Page;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.util.HtmlUtils;

/**
 * WEB 受注の画面の速さ（U4 の PD22、NFR1.13 から NFR1.16）。故障を起こす部品は試験のアプリにしかないので、試験のアプリの上で、答えの画面が届くまでを測る。
 * ふだんの検査には入れず、bouquet:perf で動かす。
 */
@DisplayName("WEB 受注の画面の速さ")
class OrderSpeedPerf extends EntryTestApp {

  /** 1 回目は数えないので、20 回を数えるには 21 回動かす。 */
  private static final int ROUNDS = 21;

  private static final double REQUIRED_RATIO = 19.0 / 20;
  private static final int BOUQUETS = 50;
  private static final int ORDERS = 1_000;
  private static final int LINES = 10;
  private static final String PLACE = "/order/place";
  private static final String EDIT = "/order/edit";

  /** 画面での確かめの上限（NFR1.16）。 */
  private static final double CHECK_LIMIT_MILLIS = 200;

  private final PerfReport report = new PerfReport();
  private final LocalDate today = LocalDate.now(ZoneId.of("Asia/Tokyo"));

  @Test
  @DisplayName(
      "C1、C2、確認、確定、戻る操作の答えごとに、20 回中 19 回以上が 2 秒以内。画面での確かめは Chrome と Edge で 20 回中 19 回以上が 0.2 秒以内")
  void answersWithinLimits() {
    String measured = insertData();
    String hidden = registerBouquet("隠す花束 " + UUID.randomUUID().toString().substring(0, 8), "5");
    database
        .sql("UPDATE bouquet SET listed = FALSE WHERE bouquet_id = :id")
        .param("id", hidden)
        .update();
    for (int round = 0; round < ROUNDS; round++) {
      measureRound(measured, hidden);
    }
    List<String> slowChecks = new ArrayList<>();
    for (String channel : List.of("chrome", "msedge")) {
      slowChecks.addAll(measureScreenChecks(channel, measured));
    }
    report.note(
        "データ：「出す」の花束 %d 種類（測る花束は構成 %d 行）、上限いっぱいの受注 %d 件".formatted(BOUQUETS, LINES, ORDERS));
    report.note("時間は、要求を送ってから答えの画面が届くまで（試験のアプリの上で測る）");
    report.write("order-speed.md", "WEB 受注の画面の速さ（PD22、NFR1.13 から NFR1.16）");

    assertThat(report.slowerThan(REQUIRED_RATIO)).isEmpty();
    assertThat(slowChecks).isEmpty();
  }

  /** 花束 50 種類（1 つは構成 10 行）と、上限いっぱいの受注 1,000 件。測る花束の番号を返す。 */
  private String insertData() {
    List<BouquetInput.Line> lines =
        IntStream.range(0, LINES)
            .mapToObj(line ->
                new BouquetInput.Line(
                    registerMaterial("測る花材 " + line + " " + UUID.randomUUID()), "3"))
            .toList();
    CatalogSaveResult<BouquetView> saved =
        catalog.registerBouquet(new BouquetInput("構成 10 行の花束", "5500", lines, true));
    String measured = ((CatalogSaveResult.Saved<BouquetView>) saved).item().bouquetId();
    for (int number = 1; number < BOUQUETS; number++) {
      registerBouquet("架空の花束 " + number + " " + UUID.randomUUID().toString().substring(0, 8), "3");
    }
    OffsetDateTime now = OffsetDateTime.now(ZoneId.of("Asia/Tokyo"));
    for (int number = 0; number < ORDERS; number++) {
      placeFullOrder(measured, today.plusDays(3 + number % 20), now);
    }
    return measured;
  }

  private void placeFullOrder(String bouquetId, LocalDate deliveryDate, OffsetDateTime now) {
    var input = FullInputs.order(bouquetId, deliveryDate.toString());
    var checked = ordering.checkOrder(input, now);
    assertThat(checked).isInstanceOf(OrderCheckResult.Ok.class);
    ordering.placeOrder(
        input,
        ((OrderCheckResult.Ok) checked).quote(),
        UUID.randomUUID().toString(),
        OrderChannel.WEB,
        now);
  }

  private void measureRound(String measured, String hidden) {
    EntryClient client = newClient();
    String entry = "/order?bouquetId=" + measured;
    measure("C1 花束 50 種類", () -> client.get("/"), 200);
    measure("C1 0 件", () -> whileNothingListed(() -> client.get("/")), 200);
    measure("C1 読み込めない", () -> whileBouquetListBreaks(() -> client.get("/")), 500);
    String page = measure("C2 を開く", () -> client.get(entry), 200).body();
    String token = csrfIn(page);
    Map<String, String> full = fullFields(hiddenFields(page), token);

    HttpResponse<String> confirmation =
        measure("確認 ok", () -> client.post("/order/confirm", full), 200);
    measure("確認 8 つの欄の誤り", () -> client.post("/order/confirm", wrongFields(full)), 200);
    Map<String, String> hiddenBouquet = new LinkedHashMap<>(full);
    hiddenBouquet.put("bouquetId", hidden);
    measure("確認 notOrderable", () -> client.post("/order/confirm", hiddenBouquet), 409);
    measure(
        "確認 故障", () -> whileBouquetReadingBreaks(() -> client.post("/order/confirm", full)), 500);

    // 構成の行は同じ名前の見えない欄が並ぶので、C3 のフォームの見えない欄をそのまま送る
    String place = formOf(confirmation.body(), PLACE);
    measure("確定 placed", () -> client.sendBack(fresh(place), PLACE, Map.of()), 200);
    String changed = withValue(fresh(place), "price", "1");
    measure("確定 quoteChanged", () -> client.sendBack(changed, PLACE, Map.of()), 409);
    String notOrderable = withValue(fresh(place), "bouquetId", hidden);
    measure("確定 notOrderable", () -> client.sendBack(notOrderable, PLACE, Map.of()), 409);
    String late = withValue(fresh(place), "deliveryDate", today.plusDays(1).toString());
    measure("確定 deliveryDateOutOfRange", () -> client.sendBack(late, PLACE, Map.of()), 409);
    String invalid = withValue(fresh(late), "recipientPhone", "123");
    measure("確定 invalidInput（届け日の範囲の外も重なる）", () -> client.sendBack(invalid, PLACE, Map.of()), 409);
    measure(
        "確定 保存できなかった",
        () -> whileOrderSavingBreaks(() -> client.sendBack(fresh(place), PLACE, Map.of())),
        500);

    String edit = formOf(confirmation.body(), EDIT);
    Map<String, String> purpose = Map.of("purpose", "edit");
    measure("戻る操作 C2", () -> client.sendBack(withoutPurpose(edit), EDIT, purpose), 200);
    measure(
        "戻る操作 開けなかった",
        () -> whileBouquetReadingBreaks(() -> client.sendBack(withoutPurpose(edit), EDIT, purpose)),
        500);
  }

  /** C3 の 2 つのフォームのうち、決めた送り先のフォーム。 */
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

  /** 新しい送信の印にした写し。確定は印ごとに 1 回だけ受け付けるので、回ごとに替える。 */
  private static String fresh(String form) {
    return withValue(form, "submissionKey", UUID.randomUUID().toString().replace("-", ""));
  }

  /** ボタンの purpose は見えない欄ではないので、送るときに足す。見えない欄にあれば除く。 */
  private static String withoutPurpose(String form) {
    return form.replaceAll("<input type=\"hidden\" name=\"purpose\"[^>]*>", "");
  }

  /** 画面での確かめを、ページの中の時刻で測る。上限を超えた回が多ければ、その操作の名前を返す。 */
  private List<String> measureScreenChecks(String channel, String measured) {
    List<Double> submits = new ArrayList<>();
    List<Double> leaves = new ArrayList<>();
    try (Browsers browsers = Browsers.open(channel)) {
      Page page = browsers.newPage(1280);
      for (int round = 0; round < ROUNDS; round++) {
        page.navigate("http://localhost:" + port + "/order?bouquetId=" + measured);
        page.getByTestId("recipient-name").fill(FullInputs.NAME);
        page.getByTestId("recipient-address").fill(FullInputs.LINES);
        page.getByTestId("recipient-phone").fill(FullInputs.PHONE);
        page.getByTestId("message").fill(FullInputs.LINES);
        page.getByTestId("customer-name").fill(FullInputs.NAME);
        page.getByTestId("customer-phone").fill(FullInputs.PHONE);
        page.getByTestId("customer-email").fill(FullInputs.EMAIL);
        Object times =
            page.evaluate(
                """
                async () => {
                  const shown = () => new Promise((resolve) => requestAnimationFrame(() => resolve()));
                  let start = performance.now();
                  document.querySelector('[data-testid=order-confirm]').click();
                  await shown();
                  const submit = performance.now() - start;
                  // 届け日だけを選ばずに押したので、誤りの一覧が出て、画面は移らない
                  const listed = document.querySelector('[data-testid=error-list]') !== null;
                  const date = document.querySelector('[data-testid=delivery-date]');
                  date.focus();
                  date.selectedIndex = 1;
                  start = performance.now();
                  date.blur();
                  await shown();
                  const leave = performance.now() - start;
                  const cleared = document.getElementById('deliveryDate-error') === null;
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
        "%s 画面での確かめ：押して一覧が見えるまで 最大 %.1f ms、欄を離れて文が消えるまで 最大 %.1f ms（20 回）"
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
    assertThat(answer.get().statusCode())
        .as(() -> operation + "\n" + shownText(answer.get().body()))
        .isEqualTo(status);
    return answer.get();
  }

  /** 違う答えだったときに原因を読めるように、画面の文を短くして返す。 */
  private static String shownText(String page) {
    String text = page.replaceAll("(?s)<(script|style)[^>]*>.*?</\\1>", " ");
    text = text.replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ").strip();
    return text.substring(0, Math.min(text.length(), 600));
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

  private Map<String, String> fullFields(Map<String, String> hidden, String token) {
    Map<String, String> sent = new LinkedHashMap<>(hidden);
    sent.put("deliveryDate", today.plusDays(3).toString());
    sent.put("recipientName", FullInputs.NAME);
    sent.put("recipientAddress", FullInputs.LINES);
    sent.put("recipientPhone", FullInputs.PHONE);
    sent.put("message", FullInputs.LINES);
    sent.put("customerName", FullInputs.NAME);
    sent.put("customerPhone", FullInputs.PHONE);
    sent.put("customerEmail", FullInputs.EMAIL);
    sent.put("_csrf", token);
    return sent;
  }

  /** 8 つの欄のすべてが誤り。 */
  private static Map<String, String> wrongFields(Map<String, String> full) {
    Map<String, String> sent = new LinkedHashMap<>(full);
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

  private static double max(List<Double> times) {
    return times.stream().mapToDouble(Double::doubleValue).max().orElse(0);
  }

  private static long within(List<Double> times) {
    return times.stream().filter(time -> time <= CHECK_LIMIT_MILLIS).count();
  }
}
