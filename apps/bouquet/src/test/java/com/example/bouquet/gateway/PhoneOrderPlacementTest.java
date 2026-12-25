package com.example.bouquet.gateway;

import static com.example.bouquet.gateway.EntryClient.hiddenFields;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.example.bouquet.gateway.EntryScreenPage.ShownError;
import com.example.bouquet.inventoryprojection.application.InventoryProjection;
import com.example.bouquet.inventoryprojection.application.MaterialProjection.DayFigure;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * S7 の受け付け（W47 の 7 から 10、BR39.2 から BR39.6、BR40.1、BR40.2、BR42.1、BR42.3、SD47 から
 * SD49、AC6.1.1、AC6.1.2）。
 */
@Tag("u8")
@DisplayName("S7 の受け付け")
class PhoneOrderPlacementTest extends EntryTestApp {

  private static final String NOT_COMPLETED = "受け付けは完了していません";
  private static final String PLACE_BUTTON = "この内容で受け付ける";
  private static final Pattern MOVED =
      Pattern.compile(
          "/staff/orders\\?order=(A-\\d{4,})&phoneOrder=(placed|resent)(&differs=yes)?");

  /** 記録とアドレスに出てはいけない、架空の目印の値。 */
  private static final List<String> MARKS =
      List.of(
          "電話目印の届け先",
          "電話目印の住所 1-2-3",
          "000-1111-2222",
          "電話目印のメッセージ",
          "電話目印の注文者",
          "000-3333-4444",
          "phone-mark@example.com");

  private final LocalDate today = LocalDate.now(ZoneId.of("Asia/Tokyo"));

  @Autowired InventoryProjection projection;

  @AfterEach
  void resetSteps() {
    SteppedMonotonicClock.STEP.set(null);
  }

  @Test
  @DisplayName(
      "受け付けると S2 に移り、channel は phone。送り直しは resent、内容を変えると differs=yes で、受注は 1 件のまま（BR39.2、BR39.4、BR40.1）")
  void placesOncePerKey() {
    PhoneTrip trip = new PhoneTrip("電話で受け付ける花束");

    HttpResponse<String> placed = trip.place();
    Matcher moved = moved(placed);
    assertThat(moved.group(2)).isEqualTo("placed");
    assertThat(moved.group(3)).isNull();
    String number = moved.group(1);
    assertThat(channelOf(number)).isEqualTo("phone");

    Matcher resent = moved(trip.place());
    assertThat(resent.group(1)).isEqualTo(number);
    assertThat(resent.group(2)).isEqualTo("resent");
    assertThat(resent.group(3)).isNull();

    trip.fields.put("recipientName", "直した電話の届け先");
    Matcher differs = moved(trip.place());
    assertThat(differs.group(1)).isEqualTo(number);
    assertThat(differs.group(3)).isEqualTo("&differs=yes");

    assertThat(ordersWithKey(trip.fields.get("submissionKey"))).isEqualTo(1);
    assertThat(
            database
                .sql("SELECT recipient_name FROM orders WHERE order_number = :number")
                .param("number", number)
                .query(String.class)
                .single())
        .isEqualTo(MARKS.get(0));
  }

  @Test
  @DisplayName(
      "送る本文の channel は読まない。S7 から web を送っても phone、C3 から phone を送っても web（SD47、BR40.1、NFR7.38）")
  void ignoresSentChannel() {
    PhoneTrip phone = new PhoneTrip("経路を送る電話の花束");
    phone.fields.put("channel", "web");
    assertThat(channelOf(moved(phone.place()).group(1))).isEqualTo("phone");

    EntryClient customer = newClient();
    String entry = "/order?bouquetId=" + phone.bouquetId;
    Map<String, String> sent = new LinkedHashMap<>(hiddenFields(customer.get(entry).body()));
    sent.putAll(phone.entered());
    sent.put("_csrf", customer.csrf(entry));
    Map<String, String> confirmed =
        new LinkedHashMap<>(hiddenFields(customer.post("/order/confirm", sent).body()));
    confirmed.put("channel", "phone");
    confirmed.put("_csrf", customer.csrf(entry));
    String completion = customer.post("/order/place", confirmed).body();
    Matcher number = Pattern.compile("A-\\d{4,}").matcher(completion);
    assertThat(number.find()).isTrue();
    assertThat(channelOf(number.group())).isEqualTo("web");
  }

  @Test
  @DisplayName("quoteChanged は前と今の値を示し、今の内容で受け付けられる。印は同じ（BR39.5）")
  void showsChangedQuote() {
    PhoneTrip trip = new PhoneTrip("電話で値上げする花束");
    database
        .sql("UPDATE bouquet SET price = 6000 WHERE bouquet_id = :id")
        .param("id", trip.bouquetId)
        .update();

    HttpResponse<String> refused = trip.place();

    assertThat(refused.statusCode()).isEqualTo(409);
    assertThat(refused.body())
        .contains(
            NOT_COMPLETED,
            "確認している間に、花束の内容が変わりました",
            "価格：5,500 円 から 6,000 円",
            "6,000 円（税込）",
            PLACE_BUTTON,
            "入力に戻って直す",
            "data-answer-screen");
    assertThat(hiddenFields(refused.body()))
        .containsEntry("submissionKey", trip.fields.get("submissionKey"))
        .containsEntry("price", "6000");

    trip.take(refused);
    assertThat(moved(trip.place()).group(2)).isEqualTo("placed");
  }

  @Test
  @DisplayName("notOrderable は、花束を選ばれていない入力の画面に、入力を残して選び直してもらう（BR38.2、BR39.5）")
  void asksToChooseAnotherBouquet() {
    PhoneTrip trip = new PhoneTrip("電話で受け付ける前に隠す花束");
    database
        .sql("UPDATE bouquet SET listed = FALSE WHERE bouquet_id = :id")
        .param("id", trip.bouquetId)
        .update();

    HttpResponse<String> refused = trip.place();

    assertThat(refused.statusCode()).isEqualTo(409);
    assertThat(EntryScreenPage.errorList(refused.body()))
        .containsExactly(Map.entry("bouquetId", "この花束は、いま注文できません。別の花束を選んでください"));
    assertThat(refused.body())
        .contains("電話の注文を入力する", "value=\"" + MARKS.get(4) + "\"", "data-answer-screen")
        .containsPattern("<option value=\"\" selected");
    assertThat(hiddenFields(refused.body()))
        .containsEntry("submissionKey", trip.fields.get("submissionKey"));
  }

  @Test
  @DisplayName("deliveryDateOutOfRange は「届け日を選び直す」だけを置き、押すと届け日を選ばれていない入力の画面を開く（BR39.5）")
  void asksForAnotherDate() {
    PhoneTrip trip = new PhoneTrip("電話で日が過ぎる花束");
    trip.fields.put("deliveryDate", today.plusDays(1).toString());

    HttpResponse<String> refused = trip.place();

    assertThat(refused.statusCode()).isEqualTo(409);
    assertThat(refused.body())
        .contains(NOT_COMPLETED, "届け日を選び直してください", "届け日を選び直す", "data-answer-screen")
        .contains("name=\"purpose\" value=\"chooseDeliveryDate\"")
        .doesNotContain(PLACE_BUTTON, "入力に戻って直す");

    trip.take(refused);
    HttpResponse<String> entry = trip.edit("chooseDeliveryDate");
    assertThat(entry.body()).contains("value=\"" + MARKS.get(0) + "\"");
    assertThat(EntryScreenPage.fieldErrors(entry.body()))
        .containsExactly(new ShownError("deliveryDate", "outOfRange", "届け日を選び直してください"));
    assertThat(hiddenFields(entry.body()))
        .containsEntry("submissionKey", trip.fields.get("submissionKey"));
  }

  @Test
  @DisplayName("invalidInput は、入力を残した入力の画面に誤りを示す。印は同じ（BR39.5）")
  void showsInvalidInput() {
    PhoneTrip trip = new PhoneTrip("電話で受け付けで誤る花束");
    trip.fields.put("recipientPhone", "123");

    HttpResponse<String> refused = trip.place();

    assertThat(refused.statusCode()).isEqualTo(409);
    assertThat(refused.body())
        .contains("電話の注文を入力する", "1 か所を直してください", "data-answer-screen")
        .containsPattern("<option value=\"" + trip.bouquetId + "\" selected");
    assertThat(EntryScreenPage.fieldErrors(refused.body()))
        .extracting(ShownError::id, ShownError::kind)
        .containsExactly(tuple("recipientPhone", "badFormat"));
    assertThat(hiddenFields(refused.body()))
        .containsEntry("submissionKey", trip.fields.get("submissionKey"));
  }

  @Test
  @DisplayName("保存できなかったときは 500 で、文と番号を示し、確認の画面の見えない欄と印を残す。番号は記録の故障の行と同じ（BR39.6、NFR11.30）")
  void keepsConfirmationOnFault() {
    PhoneTrip trip = new PhoneTrip("電話で保存できない花束");

    HttpResponse<String> response = whileOrderSavingBreaks(trip::place);

    assertThat(response.statusCode()).isEqualTo(500);
    assertThat(response.body())
        .contains(
            "受け付けは完了していません。受注を送れませんでした。入力した内容は残っています。もう一度お試しください",
            PLACE_BUTTON,
            "data-answer-screen");
    Matcher inquiry = Pattern.compile("問い合わせの番号：([0-9a-z]{8})").matcher(response.body());
    assertThat(inquiry.find()).as("問い合わせの番号がある").isTrue();
    assertThat(log().lines().filter(line -> line.contains("id=" + inquiry.group(1))))
        .singleElement()
        .asString()
        .contains("op=placeOrder kind=fault", "channel=phone");
    assertThat(hiddenFields(response.body()))
        .containsEntry("submissionKey", trip.fields.get("submissionKey"))
        .containsEntry("recipientName", MARKS.get(0));
    assertThat(ordersWithKey(trip.fields.get("submissionKey"))).isZero();
  }

  @Test
  @DisplayName("受け付けた電話の受注は、在庫推移の出荷日の出庫予定に入る（AC6.1.2）")
  void addsDemandToProjection() {
    PhoneTrip trip = new PhoneTrip("電話で在庫推移を見る花束");
    LocalDate shipping = today.plusDays(2);
    String materialId =
        database
            .sql("SELECT material_id FROM recipe_line WHERE bouquet_id = :id")
            .param("id", trip.bouquetId)
            .query(String.class)
            .single();
    long before = demand(materialId, shipping);

    moved(trip.place());

    assertThat(demand(materialId, shipping)).isEqualTo(before + 5);
  }

  @Test
  @DisplayName("確定の記録の行は、どれも最後が channel=phone で、入力の値、印、スタッフの名前を書かない（BR42.1、BR42.3、NFR8.16）")
  void writesPhoneChannelOnEveryLine() {
    int before = log().length();
    PhoneTrip done = new PhoneTrip("電話の記録の花束");
    moved(done.place());
    done.fields.put("recipientName", "直した電話の記録の届け先");
    moved(done.place());

    PhoneTrip changed = new PhoneTrip("電話の記録で値上げする花束");
    database
        .sql("UPDATE bouquet SET price = 6000 WHERE bouquet_id = :id")
        .param("id", changed.bouquetId)
        .update();
    changed.place();
    PhoneTrip hidden = new PhoneTrip("電話の記録で隠す花束");
    database
        .sql("UPDATE bouquet SET listed = FALSE WHERE bouquet_id = :id")
        .param("id", hidden.bouquetId)
        .update();
    hidden.place();
    PhoneTrip late = new PhoneTrip("電話の記録で日が過ぎる花束");
    late.fields.put("deliveryDate", today.plusDays(1).toString());
    late.place();
    PhoneTrip invalid = new PhoneTrip("電話の記録で誤る花束");
    invalid.fields.put("recipientPhone", "123");
    invalid.place();
    PhoneTrip broken = new PhoneTrip("電話の記録で保存できない花束");
    whileOrderSavingBreaks(broken::place);
    PhoneTrip slow = new PhoneTrip("電話の記録で時間がかかる花束");
    SteppedMonotonicClock.STEP.set(Duration.ofMillis(10_000));
    moved(slow.place());
    SteppedMonotonicClock.STEP.set(null);

    String written = log().substring(before);
    List<String> placing = written.lines().filter(line -> line.contains("op=placeOrder")).toList();
    assertThat(placing).hasSize(8).allMatch(line -> line.endsWith(" channel=phone"));
    assertThat(placing)
        .anyMatch(line -> line.contains("kind=done") && line.contains("resent=true differs=true"))
        .anyMatch(line -> line.contains("reason=quoteChanged"))
        .anyMatch(line -> line.contains("reason=notOrderable"))
        .anyMatch(line -> line.contains("reason=deliveryDateOutOfRange"))
        .anyMatch(line -> line.contains("kind=fault"))
        .anyMatch(line -> line.contains("kind=slow") && line.contains("result=placed"));
    assertThat(written).doesNotContain(MARKS.toArray(String[]::new));
    assertThat(String.join("\n", placing))
        .doesNotContain(done.fields.get("submissionKey"), done.staffName);
  }

  @Test
  @DisplayName("移る先のアドレスと答えに、入力の値と印がない。答えはどれも no-store（BR42.3、SD49、NFR8.15）")
  void keepsValuesOutOfAddress() {
    PhoneTrip trip = new PhoneTrip("電話でアドレスを見る花束");

    HttpResponse<String> placed = trip.place();

    String address = location(placed);
    assertThat(address).doesNotContain(MARKS.toArray(String[]::new));
    assertThat(address).doesNotContain(trip.fields.get("submissionKey"), trip.staffName);
    assertThat(placed.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
  }

  @Test
  @DisplayName("ログインせずに送ると S1 に移り、CSRF の値のない送りは 403 で、どちらも受注が増えない（BR41.1、NFR7.39）")
  void refusesWithoutLoginOrToken() {
    PhoneTrip trip = new PhoneTrip("電話で入り口を確かめる花束");
    int before = orders();

    HttpResponse<String> anonymous =
        newClient().post("/staff/phone-orders/place", new LinkedHashMap<>(trip.fields));
    assertThat(anonymous.statusCode()).isIn(303, 403);
    HttpResponse<String> withoutToken =
        trip.client.post("/staff/phone-orders/place", new LinkedHashMap<>(trip.fields));
    assertThat(withoutToken.statusCode()).isEqualTo(403);

    assertThat(orders()).isEqualTo(before);
  }

  private static Matcher moved(HttpResponse<String> response) {
    assertThat(response.statusCode()).isEqualTo(303);
    Matcher moved = MOVED.matcher(location(response));
    assertThat(moved.matches()).as(location(response)).isTrue();
    return moved;
  }

  private String channelOf(String number) {
    return database
        .sql("SELECT channel FROM orders WHERE order_number = :number")
        .param("number", number)
        .query(String.class)
        .single();
  }

  private int ordersWithKey(String key) {
    return database
        .sql("SELECT COUNT(*) FROM orders WHERE submission_key = :key")
        .param("key", key)
        .query(Integer.class)
        .single();
  }

  private int orders() {
    return database.sql("SELECT COUNT(*) FROM orders").query(Integer.class).single();
  }

  private long demand(String materialId, LocalDate date) {
    return projection
        .getProjection(7, false, OffsetDateTime.now(ZoneId.of("Asia/Tokyo")))
        .materials()
        .stream()
        .filter(material -> material.materialId().equals(materialId))
        .flatMap(material -> material.days().stream())
        .filter(day -> day.date().equals(date))
        .mapToLong(DayFigure::demand)
        .sum();
  }

  /** S7 の確認の画面まで進んだ 1 人のスタッフ。fields は、次に送る確認の画面の見えない欄の値。 */
  private final class PhoneTrip {

    private static final String NEW = "/staff/phone-orders/new";

    private final EntryClient client = newClient();
    private final String bouquetId;
    private final String staffName;
    private final Map<String, String> fields = new LinkedHashMap<>();

    private PhoneTrip(String name) {
      bouquetId = registerBouquet(name + " " + UUID.randomUUID().toString().substring(0, 8), "5");
      staffName = "phone-trip-" + UUID.randomUUID().toString().substring(0, 8);
      client.login(staffName, registerStaff(staffName));
      Map<String, String> sent = new LinkedHashMap<>(hiddenFields(client.get(NEW).body()));
      sent.putAll(entered());
      sent.put("_csrf", client.csrf(NEW));
      HttpResponse<String> confirmation = client.post("/staff/phone-orders/check", sent);
      assertThat(confirmation.body()).contains("action=\"/staff/phone-orders/place\"");
      take(confirmation);
    }

    /** 入力の欄の値。届け日は 3 日後。 */
    private Map<String, String> entered() {
      Map<String, String> values = new LinkedHashMap<>();
      values.put("bouquetId", bouquetId);
      values.put("deliveryDate", today.plusDays(3).toString());
      values.put("recipientName", MARKS.get(0));
      values.put("recipientAddress", MARKS.get(1));
      values.put("recipientPhone", MARKS.get(2));
      values.put("message", MARKS.get(3));
      values.put("customerName", MARKS.get(4));
      values.put("customerPhone", MARKS.get(5));
      values.put("customerEmail", MARKS.get(6));
      return values;
    }

    /** 答えの画面の見えない欄を、次に送る値にする。 */
    private void take(HttpResponse<String> answer) {
      fields.clear();
      fields.putAll(hiddenFields(answer.body()));
    }

    private HttpResponse<String> place() {
      return client.post("/staff/phone-orders/place", withToken());
    }

    private HttpResponse<String> edit(String purpose) {
      Map<String, String> sent = withToken();
      sent.put("purpose", purpose);
      return client.post("/staff/phone-orders/edit", sent);
    }

    private Map<String, String> withToken() {
      Map<String, String> sent = new LinkedHashMap<>(fields);
      sent.put("_csrf", client.csrf(NEW));
      return sent;
    }
  }
}
