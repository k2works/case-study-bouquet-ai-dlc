package com.example.bouquet.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.RunningApp;
import com.example.bouquet.bootstrap.StaffSeed;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@Tag("u1")
@DisplayName("保存の直後の強制終了")
class SavedDataSurvivesIT {

  private static final String MATERIALS = "/staff/materials";
  private static final String STOCK = "/staff/stock";
  private static final Pattern MATERIAL_ID = Pattern.compile("stock\\?materialId=([0-9a-f-]+)");

  /** 架空のデータのうち、花材が 1 種類だけの花束を注文する C2 のアドレス。 */
  private static final Pattern ORDER_ADDRESS =
      Pattern.compile("/order\\?bouquetId=[0-9a-f-]+(?=\" aria-label=\"この花束を注文する：チューリップの花束)");

  /** ふだんの検査では 5 回。bouquet:perf では 10 回にする（NFR3.3）。 */
  private static final int TIMES = Integer.getInteger("bouquet.test.times", 5);

  /** 入荷予定と「入荷した」は、ふだんの検査では 1 回。bouquet:perf では 10 回にする（NFR3.8）。 */
  private static final int ARRIVAL_TIMES = Integer.getInteger("bouquet.test.times", 1);

  @TempDir Path varDir;

  private final int port = RunningApp.freePort();
  private final EntryClient client = new EntryClient(port);
  private final String today = LocalDate.now(ZoneId.of("Asia/Tokyo")).toString();

  private String password;

  @Test
  @DisplayName("在庫を保存したと答えた直後に強制で終わらせても、起動し直すと、保存した在庫が残っている（NFR3.3）")
  void keepsStockAfterForcedStop() {
    password = StaffSeed.register(varDir, "hanako", "架空 花子");
    String materialId = whileRunning(this::registerMaterial);

    for (int version = 0; version < TIMES; version++) {
      String opened = String.valueOf(version);
      String quantity = String.valueOf(100 + version);

      HttpResponse<String> response = whileRunning(() -> save(materialId, opened, quantity));
      assertThat(response.statusCode()).isEqualTo(200);

      String page = whileRunning(() -> client.get(STOCK + "?materialId=" + materialId).body());
      assertThat(page)
          .contains("value=\"" + quantity + "\"", "value=\"" + today + "\"")
          .contains("name=\"version\" value=\"" + (version + 1) + "\"");
    }
  }

  @Test
  @Tag("u2")
  @DisplayName("入荷予定を保存したと答えた直後に強制で終わらせても、起動し直すと、保存した予定が残っている（NFR3.8）")
  void keepsArrivalsAfterForcedStop() {
    password = StaffSeed.register(varDir, "hanako", "架空 花子");
    String materialId = whileRunning(this::registerMaterial);

    for (int version = 0; version < ARRIVAL_TIMES; version++) {
      String opened = String.valueOf(version);
      String quantity = String.valueOf(100 + version);

      HttpResponse<String> response = whileRunning(() -> saveArrival(materialId, opened, quantity));
      assertThat(response.statusCode()).isEqualTo(200);
      assertThat(response.body()).contains("入荷予定を保存しました");

      String page = whileRunning(() -> client.get(STOCK + "?materialId=" + materialId).body());
      assertThat(page)
          .contains("value=\"" + quantity + "\"", "value=\"" + today + "\"")
          .contains("name=\"arrivalVersion\" value=\"" + (version + 1) + "\"");
    }
  }

  @Test
  @Tag("u2")
  @DisplayName("在庫に移したと答えた直後に強制で終わらせても、起動し直すと、足した本数が残り、予定は消えている（AC4.3.1、NFR3.8）")
  void keepsReceiptAfterForcedStop() {
    password = StaffSeed.register(varDir, "hanako", "架空 花子");
    String materialId = whileRunning(this::registerMaterial);
    String address = STOCK + "?materialId=" + materialId;
    whileRunning(() -> save(materialId, "0", "100"));

    for (int time = 0; time < ARRIVAL_TIMES; time++) {
      String planVersion = String.valueOf(2 * time);
      String stockVersion = String.valueOf(1 + time);
      HttpResponse<String> received =
          whileRunning(() -> {
            saveArrival(materialId, planVersion, "7");
            return receive(client.get(address).body(), materialId, stockVersion);
          });
      assertThat(received.statusCode()).isEqualTo(200);
      assertThat(received.body()).contains("7 本を在庫に移しました");

      String page = whileRunning(() -> client.get(address).body());
      assertThat(page)
          .contains("value=\"" + (100 + 7 * (time + 1)) + "\"")
          .contains("name=\"version\" value=\"" + (2 + time) + "\"")
          .contains("name=\"arrivalVersion\" value=\"" + (2 * time + 2) + "\"")
          .doesNotContain("name=\"openedArrivalId\"");
    }
  }

  @Test
  @DisplayName("受注番号を示した直後に強制で終わらせても、起動し直すと、その受注が 1 件だけ残っている（NFR3.3）")
  void keepsOrderAfterForcedStop() {
    StaffSeed.insertSampleData(varDir);

    for (int time = 1; time <= TIMES; time++) {
      Map<String, String> order = new LinkedHashMap<>();
      // 架空のデータの受注が 4 件あるので、5 から始まる。消えていれば番号が戻り、重なっていれば進みすぎる
      String expected = "A-%04d".formatted(4 + time);

      String placed =
          whileRunningForCustomer(() -> {
            order.putAll(confirmOrder());
            return placeOrder(order);
          });
      assertThat(placed).contains(expected);

      String again = whileRunningForCustomer(() -> placeOrder(order));
      assertThat(again).contains(expected).doesNotContain("先に送った内容");
    }
  }

  /** 起動し、ログインせずに操作の答えを受け取ったら、すぐに強制で終わらせる。 */
  private <T> T whileRunningForCustomer(Supplier<T> operation) {
    try (RunningApp _ = RunningApp.start(varDir, port)) {
      return operation.get();
    }
  }

  /** 最初の花束を選んで入力し、C3 の見えない欄を返す。 */
  private Map<String, String> confirmOrder() {
    Matcher bouquet = ORDER_ADDRESS.matcher(client.get("/").body());
    assertThat(bouquet.find()).isTrue();
    String entry = bouquet.group();
    Map<String, String> fields = EntryClient.hiddenFields(client.get(entry).body());
    fields.put("_csrf", client.csrf(entry));
    fields.put("deliveryDate", LocalDate.parse(today).plusDays(5).toString());
    fields.put("recipientName", "見本 一郎");
    fields.put("recipientAddress", "架空県見本市見本町 1-2-3");
    fields.put("recipientPhone", "000-0000-0000");
    fields.put("customerName", "見本 花子");
    fields.put("customerPhone", "000-0000-0001");
    Map<String, String> order =
        EntryClient.hiddenFields(client.post("/order/confirm", fields).body());
    order.put("_csrf", fields.get("_csrf"));
    assertThat(order).containsKeys("materialId", "submissionKey");
    return order;
  }

  private String placeOrder(Map<String, String> order) {
    HttpResponse<String> response = client.post("/order/place", order);
    assertThat(response.statusCode()).isEqualTo(200);
    return response.body();
  }

  /** 起動してログインし、操作の答えを受け取ったら、すぐに強制で終わらせる。 */
  private <T> T whileRunning(Supplier<T> operation) {
    try (RunningApp app = RunningApp.start(varDir, port)) {
      assertThat(client.login("hanako", password).statusCode()).as(app.output()).isEqualTo(303);
      return operation.get();
    }
  }

  private String registerMaterial() {
    client.submit(MATERIALS + "?add", MATERIALS, "name", "バラ（赤）", "shelfLifeDays", "5");
    Matcher matcher = MATERIAL_ID.matcher(client.get(MATERIALS).body());
    assertThat(matcher.find()).isTrue();
    return matcher.group(1);
  }

  private HttpResponse<String> saveArrival(String materialId, String version, String quantity) {
    String[] fields = {
      "materialId", materialId,
      "arrivalVersion", version,
      "arrivalId", "",
      "expectedOn", today,
      "arrivalQuantity", quantity
    };
    return client.submit(STOCK, STOCK + "/arrivals", fields);
  }

  /** 画面にある 1 つの予定を、今日届いたものとして移す。在庫は今日入力したので、答えも送る。 */
  private HttpResponse<String> receive(String page, String materialId, String stockVersion) {
    Map<String, String> opened = EntryClient.hiddenFields(page);
    String[] fields = {
      "materialId",
      materialId,
      "version",
      stockVersion,
      "arrivalVersion",
      opened.get("arrivalVersion"),
      "receivedArrivalId",
      opened.get("openedArrivalId"),
      "receivedOn",
      today,
      "receivedQuantity",
      "7",
      "alreadyCounted",
      "no"
    };
    return client.submit(STOCK, STOCK + "/arrivals/receive", fields);
  }

  private HttpResponse<String> save(String materialId, String version, String quantity) {
    String[] fields = {
      "materialId", materialId, "version", version, "arrivedOn", today, "quantity", quantity
    };
    return client.submit(STOCK, STOCK, fields);
  }
}
