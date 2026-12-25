package com.example.bouquet.gateway;

import static com.example.bouquet.gateway.EntryClient.hiddenFields;
import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@Tag("u4")
@DisplayName("C3 から C2 へ戻る操作（W30、SD25、SD27、SD28）")
class OrderEditTest extends EntryTestApp {

  private static final String EDIT = "/order/edit";
  private static final String ENTRY_HEADING = "注文の内容を入力する";
  private static final String CHOOSE_AGAIN = "届け日を選び直してください";
  private static final Pattern FOCUS = Pattern.compile("data-focus-on-load");

  private final LocalDate today = LocalDate.now(ZoneId.of("Asia/Tokyo"));

  @Test
  @DisplayName("操作の確かめの値がない、ほかの値なら断られ、C2 も開かず、受注は増えない（SD25、NFR7.22）")
  void refusesWithoutToken() {
    Trip trip = new Trip(registerBouquet("確かめの値のない花束", "5"));
    long before = orders();

    Map<String, String> without = new LinkedHashMap<>(trip.fields);
    HttpResponse<String> missing = trip.client.post(EDIT, without);
    without.put("_csrf", "0".repeat(36));
    HttpResponse<String> other = trip.client.post(EDIT, without);

    assertThat(missing.statusCode()).isEqualTo(403);
    assertThat(other.statusCode()).isEqualTo(403);
    assertThat(missing.body()).doesNotContain(ENTRY_HEADING, "目印の届け先");
    assertThat(other.body()).doesNotContain(ENTRY_HEADING, "目印の届け先");
    assertThat(orders()).isEqualTo(before);
  }

  @Test
  @DisplayName("GET で開くと、C1 に移す（303）")
  void leavesEditAddress() {
    HttpResponse<String> response = newClient().get(EDIT);

    assertThat(response.statusCode()).isEqualTo(303);
    assertThat(location(response)).isEqualTo("/");
  }

  @Test
  @DisplayName("見えない欄の値が、C2 の欄にそのまま文字として入る。HTML の形の文字と上限を超える値も同じ。何も保存しない（BR25.1、AC2.3.2）")
  void returnsEnteredValues() {
    Trip trip = new Trip(registerBouquet("戻って直す花束", "5"));
    trip.fields.put("recipientName", "<b>見本</b>" + "あ".repeat(60));
    trip.fields.put("message", "1 行目\n<script>alert(1)</script>");
    long before = orders();

    HttpResponse<String> response = trip.edit("edit");

    assertThat(response.statusCode()).isEqualTo(200);
    assertThat(response.headers().firstValue("Cache-Control")).hasValue("no-store");
    String page = response.body();
    assertThat(page)
        .contains(ENTRY_HEADING, "戻って直す花束", "5,500 円（税込）")
        .contains("value=\"&lt;b&gt;見本&lt;/b&gt;" + "あ".repeat(60) + "\"")
        .contains("1 行目\n&lt;script&gt;alert(1)&lt;/script&gt;</textarea>")
        .contains(">目印の住所</textarea>")
        .contains("value=\"000-0000-0011\"", "value=\"mejirushi@example.com\"")
        .doesNotContain("<b>見本</b>", "<script>alert(1)")
        .doesNotContain("か所を直してください");
    assertThat(hiddenFields(page))
        .containsEntry("submissionKey", trip.fields.get("submissionKey"))
        .containsEntry("bouquetId", trip.fields.get("bouquetId"));
    assertThat(page)
        .containsPattern("<option value=\"" + trip.fields.get("deliveryDate") + "\" selected");
    assertThat(orders()).isEqualTo(before);
  }

  @ParameterizedTest
  @ValueSource(strings = {"edit", "other", ""})
  @DisplayName("purpose が edit か、知らない値か、空なら、届け日の欄に操作の場所を移さない（BR25.1、Q10）")
  void treatsUnknownPurposeAsEdit(String purpose) {
    Trip trip = new Trip(registerBouquet("場所を移さない花束 " + purpose, "5"));

    String page = trip.edit(purpose).body();

    // 押したボタンの値は、操作の場所だけに使い、答えに書き出さない（SD25）
    assertThat(page).contains(ENTRY_HEADING).doesNotContain("data-focus-on-load", "purpose");
  }

  @Test
  @DisplayName("purpose が chooseDeliveryDate なら、届け日の欄に操作の場所の印を 1 つだけ付ける（BR25.1、RD37）")
  void focusesDeliveryDate() {
    Trip trip = new Trip(registerBouquet("届け日に移す花束", "5"));

    String page = trip.edit("chooseDeliveryDate").body();

    assertThat(FOCUS.matcher(page).results().count()).isEqualTo(1);
    assertThat(page).containsPattern("<select id=\"deliveryDate\"[^>]*data-focus-on-load");
  }

  @Test
  @DisplayName("花束が「出さない」なら、C2 に「この花束は、いま注文できません」と C1 へ進む操作を示す（BR25.1）")
  void refusesHiddenBouquet() {
    String bouquetId = registerBouquet("戻る間に隠す花束", "5");
    Trip trip = new Trip(bouquetId);
    database
        .sql("UPDATE bouquet SET listed = FALSE WHERE bouquet_id = :id")
        .param("id", bouquetId)
        .update();

    HttpResponse<String> response = trip.edit("edit");

    assertThat(response.statusCode()).isEqualTo(409);
    assertThat(response.body())
        .contains("この花束は、いま注文できません", "花束を選び直す", "href=\"/\"")
        .doesNotContain("戻る間に隠す花束");
  }

  @Test
  @DisplayName("届け日が範囲の外なら、届け日を選ばれていない状態にし、欄の下と一覧に「届け日を選び直してください」を示す（BR25.1、BR24.5）")
  void asksForAnotherDate() {
    Trip trip = new Trip(registerBouquet("日が過ぎた花束", "5"));
    trip.fields.put("deliveryDate", today.plusDays(1).toString());

    String page = trip.edit("chooseDeliveryDate").body();

    assertThat(page).doesNotContain("selected").contains("value=\"目印の届け先\"");
    assertThat(EntryScreenPage.fieldErrors(page))
        .containsExactly(
            new EntryScreenPage.ShownError("deliveryDate", "outOfRange", CHOOSE_AGAIN));
    assertThat(EntryScreenPage.errorList(page))
        .containsExactly(Map.entry("deliveryDate", CHOOSE_AGAIN));
    assertThat(FOCUS.matcher(page).results().count()).isEqualTo(1);
    assertThat(page).containsPattern("<select id=\"deliveryDate\"[^>]*data-focus-on-load");
  }

  @Test
  @DisplayName("花束を読めないときは、届いた入力のままの C3 に、文と番号を示す（500）。2 つのボタンを押せる（BR25.3、OD8）")
  void staysOnConfirmationOnFault() {
    Trip trip = new Trip(registerBouquet("戻れない花束", "5"));

    HttpResponse<String> response = whileBouquetReadingBreaks(() -> trip.edit("edit"));

    assertThat(response.statusCode()).isEqualTo(500);
    String page = response.body();
    assertThat(page)
        .contains("入力の画面を開けませんでした。もう一度お試しください", "目印の届け先", "この内容で注文する", "入力に戻って直す")
        .containsPattern("問い合わせの番号：[0-9a-z]{8}")
        .doesNotContain("注文は完了していません");
    assertThat(hiddenFields(page)).containsEntry("submissionKey", trip.fields.get("submissionKey"));
    assertThat(log()).contains("op=editOrder kind=fault");
  }

  @Test
  @DisplayName("submissionKey の形が正しくなければ断る（SD25）")
  void refusesMalformedKey() {
    Trip trip = new Trip(registerBouquet("印の違う花束", "5"));
    trip.fields.put("submissionKey", "not-a-key");

    assertThat(trip.edit("edit").statusCode()).isEqualTo(400);
  }

  @Test
  @DisplayName("100 KB を超える送り方は断られる（SD27）")
  void refusesLargeBody() {
    Trip trip = new Trip(registerBouquet("大きく送る花束", "5"));
    trip.fields.put("message", "あ".repeat(40_000));

    assertThat(trip.edit("edit").statusCode()).isEqualTo(413);
  }

  private long orders() {
    return database.sql("SELECT COUNT(*) FROM orders").query(Long.class).single();
  }

  /** C3 まで進んだ 1 人の得意先。fields は、C3 の見えない欄の値。 */
  private final class Trip {

    private final EntryClient client = newClient();
    private final String entry;
    private final Map<String, String> fields = new LinkedHashMap<>();

    private Trip(String bouquetId) {
      entry = "/order?bouquetId=" + bouquetId;
      Map<String, String> sent = new LinkedHashMap<>(hiddenFields(client.get(entry).body()));
      sent.put("deliveryDate", today.plusDays(3).toString());
      sent.put("recipientName", "目印の届け先");
      sent.put("recipientAddress", "目印の住所");
      sent.put("recipientPhone", "000-0000-0011");
      sent.put("message", "");
      sent.put("customerName", "目印の注文者");
      sent.put("customerPhone", "000-0000-0012");
      sent.put("customerEmail", "mejirushi@example.com");
      sent.put("_csrf", client.csrf(entry));
      String confirmation = client.post("/order/confirm", sent).body();
      assertThat(confirmation).contains("action=\"/order/place\"");
      fields.putAll(hiddenFields(confirmation));
    }

    private HttpResponse<String> edit(String purpose) {
      Map<String, String> sent = new LinkedHashMap<>(fields);
      if (!purpose.isEmpty()) {
        sent.put("purpose", purpose);
      }
      // 操作の確かめの値は、どの画面のものでもよい。花束を隠したあとは S1 のものを使う
      sent.put(
          "_csrf", client.csrf(client.get(entry).statusCode() == 200 ? entry : "/staff/login"));
      return client.post(EDIT, sent);
    }
  }
}
