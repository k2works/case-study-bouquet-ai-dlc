package com.example.bouquet.gateway;

import static com.example.bouquet.gateway.EntryClient.hiddenFields;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.example.bouquet.gateway.EntryScreenPage.ShownError;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u4")
@DisplayName("確定の答えごとの画面（W31、RD35）")
class PlacementAnswersTest extends EntryTestApp {

  private static final String NOT_COMPLETED = "注文は完了していません";
  private static final String PLACE_BUTTON = "この内容で注文する";
  private static final Pattern ORDER_NUMBER = Pattern.compile("A-\\d{4}");

  private final LocalDate today = LocalDate.now(ZoneId.of("Asia/Tokyo"));

  @Test
  @DisplayName("quoteChanged は 409 の C3 に、価格と構成の前と今を示し、今の内容でもう一度確定できる（BR24.3、AC2.4.4）")
  void showsChangedQuote() {
    Trip trip = new Trip("値上げと本数を変える花束");
    String material = trip.materialName();
    database
        .sql("UPDATE bouquet SET price = 6000 WHERE bouquet_id = :id")
        .param("id", trip.bouquetId)
        .update();
    database
        .sql("UPDATE recipe_line SET quantity = 7 WHERE bouquet_id = :id")
        .param("id", trip.bouquetId)
        .update();

    HttpResponse<String> refused = trip.place();

    assertThat(refused.statusCode()).isEqualTo(409);
    assertThat(refused.body())
        .contains(
            NOT_COMPLETED,
            "確認している間に、花束の内容が変わりました",
            "価格：5,500 円 から 6,000 円",
            "構成：" + material + " 5 本 から " + material + " 7 本",
            "新しい内容を確かめて、もう一度注文してください",
            "6,000 円（税込）",
            PLACE_BUTTON,
            "入力に戻って直す");
    assertThat(refused.body()).contains("data-answer-screen");
    Map<String, String> hidden = hiddenFields(refused.body());
    assertThat(hidden).containsEntry("price", "6000").containsEntry("quantity", "7");
    assertThat(hidden).containsEntry("submissionKey", trip.fields.get("submissionKey"));

    trip.take(refused);
    HttpResponse<String> placed = trip.place();

    assertThat(placed.statusCode()).isEqualTo(200);
    assertThat(placed.body()).contains("ご注文を受け付けました");
    String number = orderNumber(placed);
    assertThat(
            database
                .sql("SELECT price FROM orders WHERE order_number = :number")
                .param("number", number)
                .query(Integer.class)
                .single())
        .isEqualTo(6000);
  }

  @Test
  @DisplayName("価格だけが変わったときは、構成の前と今を示さない（BR24.3）")
  void showsOnlyWhatChanged() {
    Trip trip = new Trip("値上げだけする花束");
    database
        .sql("UPDATE bouquet SET price = 6600 WHERE bouquet_id = :id")
        .param("id", trip.bouquetId)
        .update();

    String page = trip.place().body();

    assertThat(page).contains("価格：5,500 円 から 6,600 円").doesNotContain("構成：");
  }

  @Test
  @DisplayName("notOrderable は C3 に理由と C1 へ進む操作を示し、「この内容で注文する」を置かない（BR24.4）")
  void refusesHiddenBouquet() {
    Trip trip = new Trip("確定の前に隠す花束");
    database
        .sql("UPDATE bouquet SET listed = FALSE WHERE bouquet_id = :id")
        .param("id", trip.bouquetId)
        .update();

    HttpResponse<String> refused = trip.place();

    assertThat(refused.statusCode()).isEqualTo(409);
    assertThat(refused.body())
        .contains(NOT_COMPLETED, "この花束は、いま注文できません", "花束を選び直す", "data-answer-screen")
        .doesNotContain(PLACE_BUTTON, "入力に戻って直す");
  }

  @Test
  @DisplayName(
      "deliveryDateOutOfRange は C3 に理由と「届け日を選び直す」だけを置く。押すと、届け日のほかの入力を残した C2 を開く（BR24.5、AC2.4.5）")
  void asksForAnotherDate() {
    Trip trip = new Trip("日が過ぎる花束");
    trip.fields.put("deliveryDate", today.plusDays(1).toString());

    HttpResponse<String> refused = trip.place();

    assertThat(refused.statusCode()).isEqualTo(409);
    String page = refused.body();
    assertThat(page)
        .contains(NOT_COMPLETED, "届け日を選び直してください", "届け日を選び直す", "data-answer-screen")
        .contains("name=\"purpose\" value=\"chooseDeliveryDate\"")
        .doesNotContain(PLACE_BUTTON, "入力に戻って直す");

    trip.take(refused);
    Map<String, String> sent = new LinkedHashMap<>(trip.fields);
    sent.put("purpose", "chooseDeliveryDate");
    sent.put("_csrf", trip.client.csrf(trip.entry));
    String entry = trip.client.post("/order/edit", sent).body();

    assertThat(entry).contains("value=\"目印の届け先\"").doesNotContain("selected");
    assertThat(EntryScreenPage.fieldErrors(entry))
        .containsExactly(new ShownError("deliveryDate", "outOfRange", "届け日を選び直してください"));
  }

  @Test
  @DisplayName("invalidInput は 409 の C2 に誤りと入力を示す（BR24.6）")
  void showsInvalidInput() {
    Trip trip = new Trip("確定で誤る花束");
    trip.fields.put("recipientPhone", "123");

    HttpResponse<String> refused = trip.place();

    assertThat(refused.statusCode()).isEqualTo(409);
    String page = refused.body();
    assertThat(page)
        .contains("注文の内容を入力する", "value=\"目印の注文者\"", "data-answer-screen", "1 か所を直してください");
    assertThat(EntryScreenPage.fieldErrors(page))
        .extracting(ShownError::id, ShownError::kind)
        .containsExactly(tuple("recipientPhone", "badFormat"));
    assertThat(hiddenFields(page)).containsEntry("submissionKey", trip.fields.get("submissionKey"));
  }

  @Test
  @DisplayName("invalidInput で届け日も範囲の外なら、届け日を選ばれていない状態にし、一覧の最初に「届け日を選び直してください」を足す（BR24.6、Q12）")
  void asksForAnotherDateWithInvalidInput() {
    Trip trip = new Trip("確定で誤り、日も過ぎる花束");
    trip.fields.put("recipientPhone", "123");
    trip.fields.put("deliveryDate", today.plusDays(1).toString());

    String page = trip.place().body();

    assertThat(page).contains("2 か所を直してください").doesNotContain("selected");
    assertThat(EntryScreenPage.errorList(page).keySet())
        .containsExactly("deliveryDate", "recipientPhone");
    assertThat(EntryScreenPage.errorList(page)).containsEntry("deliveryDate", "届け日を選び直してください");
  }

  @Test
  @DisplayName("保存できなかったときは、500 の C3 に BR26.1 の文と番号を示し、答えの画面の印を付ける（BR26.1、RD35）")
  void keepsConfirmationOnFault() {
    Trip trip = new Trip("保存できない花束");

    HttpResponse<String> response = whileOrderSavingBreaks(trip::place);

    assertThat(response.statusCode()).isEqualTo(500);
    assertThat(response.body())
        .contains(
            "注文は完了していません。注文を送れませんでした。入力した内容は残っています。もう一度お試しください",
            "目印の届け先",
            PLACE_BUTTON,
            "data-answer-screen")
        .containsPattern("問い合わせの番号：[0-9a-z]{8}");
  }

  @Test
  @DisplayName("2 人が同じ花束を注文しても、片方の断りの答えに、もう片方の入力と受注番号は出ない（SD28、NFR8.9）")
  void keepsOtherCustomersApart() {
    Trip first = new Trip("2 人で注文する花束");
    Trip second = first.another("2 人目の届け先");
    String number = orderNumber(first.place());
    database
        .sql("UPDATE bouquet SET price = 7000 WHERE bouquet_id = :id")
        .param("id", first.bouquetId)
        .update();

    String refused = second.place().body();

    assertThat(refused).contains("2 人目の届け先").doesNotContain("目印の届け先", number);
  }

  private static String orderNumber(HttpResponse<String> response) {
    Matcher matcher = ORDER_NUMBER.matcher(response.body());
    assertThat(matcher.find()).as("受注番号がある").isTrue();
    return matcher.group();
  }

  /** C3 まで進んだ 1 人の得意先。fields は、次に送る C3 の見えない欄の値。 */
  private final class Trip {

    private final EntryClient client = newClient();
    private final String bouquetId;
    private final String entry;
    private final Map<String, String> fields = new LinkedHashMap<>();

    private Trip(String name) {
      // 花材と花束の名前は重ねられず、50 文字までなので、短い印を足す
      this(
          registerBouquet(name + " " + UUID.randomUUID().toString().substring(0, 8), "5"),
          "目印の届け先");
    }

    private Trip(String bouquetId, String recipient) {
      this.bouquetId = bouquetId;
      entry = "/order?bouquetId=" + bouquetId;
      Map<String, String> sent = new LinkedHashMap<>(hiddenFields(client.get(entry).body()));
      sent.put("deliveryDate", today.plusDays(3).toString());
      sent.put("recipientName", recipient);
      sent.put("recipientAddress", "目印の住所");
      sent.put("recipientPhone", "000-0000-0011");
      sent.put("message", "");
      sent.put("customerName", "目印の注文者");
      sent.put("customerPhone", "000-0000-0012");
      sent.put("customerEmail", "");
      sent.put("_csrf", client.csrf(entry));
      HttpResponse<String> confirmation = client.post("/order/confirm", sent);
      assertThat(confirmation.body()).contains("action=\"/order/place\"");
      take(confirmation);
    }

    private Trip another(String recipient) {
      return new Trip(bouquetId, recipient);
    }

    private String materialName() {
      return fields.get("materialName");
    }

    private void take(HttpResponse<String> response) {
      fields.clear();
      fields.putAll(hiddenFields(response.body()));
    }

    private HttpResponse<String> place() {
      Map<String, String> sent = new LinkedHashMap<>(fields);
      sent.put(
          "_csrf", client.csrf(client.get(entry).statusCode() == 200 ? entry : "/staff/login"));
      return client.post("/order/place", sent);
    }
  }
}
