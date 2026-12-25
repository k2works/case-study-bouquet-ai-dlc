package com.example.bouquet.gateway;

import static com.example.bouquet.gateway.EntryClient.csrfIn;
import static com.example.bouquet.gateway.EntryClient.hiddenFields;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.gateway.EntryScreenPage.ShownError;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@Tag("u4")
@DisplayName("戻る操作と日付の境目（RD34、RD39、NFR3.18、NFR14.9）")
class OrderRoundTripTest extends EntryTestApp {

  private static final ZoneId JAPAN = ZoneId.of("Asia/Tokyo");
  private static final Pattern FIRST_DATE =
      Pattern.compile("<option value=\"(\\d{4}-\\d{2}-\\d{2})\"");

  @Test
  @DisplayName("C3 と C2 を 5 回行き来してから確定し、直して送り直しても、受注は 1 件で、送り直しは内容の違いとして記録される")
  void goesBackAndForthFiveTimes() {
    Trip trip = new Trip("行き来する花束", null);
    String key = trip.fields.get("submissionKey");
    long before = orders();

    for (int round = 0; round < 5; round++) {
      HttpResponse<String> entry = trip.edit("edit");
      assertThat(entry.statusCode()).isEqualTo(200);
      assertThat(hiddenFields(entry.body())).containsEntry("submissionKey", key);
      trip.confirm(entry.body());
    }
    assertThat(trip.place().statusCode()).isEqualTo(200);
    trip.fields.put("recipientName", "直した届け先");
    int logLength = log().length();
    HttpResponse<String> resent = trip.place();

    assertThat(resent.statusCode()).isEqualTo(200);
    assertThat(orders()).isEqualTo(before + 1);
    assertThat(log().substring(logLength))
        .containsPattern("op=placeOrder kind=done order=A-\\d{4} resent=true differs=true");
  }

  @ParameterizedTest
  @CsvSource({
    "2026-12-19T23:59:59+09:00, 2026-12-20T00:00:00+09:00",
    "2026-12-31T23:59:59+09:00, 2027-01-01T00:00:00+09:00"
  })
  @DisplayName("0 時をまたいで確定すると、時計を 1 回だけ読み、届け日を選び直してもらう")
  void asksForAnotherDateAcrossMidnight(OffsetDateTime confirmedAt, OffsetDateTime placedAt) {
    Trip trip = new Trip("0 時をまたぐ花束 " + confirmedAt.getDayOfMonth(), confirmedAt);

    HttpResponse<String> refused = readOnce(() -> at(placedAt, trip::place));

    assertThat(refused.statusCode()).isEqualTo(409);
    assertThat(refused.body())
        .contains("届け日を選び直してください", "name=\"purpose\" value=\"chooseDeliveryDate\"");
    trip.take(refused);
    String entry = readOnce(() -> at(placedAt, () -> trip.edit("chooseDeliveryDate"))).body();
    assertThat(entry).doesNotContain("selected");
    assertThat(EntryScreenPage.fieldErrors(entry))
        .containsExactly(new ShownError("deliveryDate", "outOfRange", "届け日を選び直してください"));
    assertThat(firstDate(entry)).isAfter(trip.deliveryDate);
  }

  @ParameterizedTest
  @CsvSource({"2026-12-19T23:59:59+09:00", "2026-12-31T23:59:59+09:00"})
  @DisplayName("0 時の前に戻る操作をすると、時計を 1 回だけ読み、選んだ届け日を残す")
  void keepsDateBeforeMidnight(OffsetDateTime when) {
    Trip trip = new Trip("0 時の前に戻る花束 " + when.getDayOfMonth(), when);

    String entry = readOnce(() -> at(when, () -> trip.edit("edit"))).body();

    assertThat(entry).contains("value=\"" + trip.deliveryDate + "\" selected");
    assertThat(EntryScreenPage.fieldErrors(entry)).isEmpty();
  }

  private long orders() {
    return database.sql("SELECT COUNT(*) FROM orders").query(Long.class).single();
  }

  private static <T> T readOnce(Supplier<T> operation) {
    int before = CLOCK_READS.get();
    T result = operation.get();
    assertThat(CLOCK_READS.get() - before).as("時計を読んだ回数").isEqualTo(1);
    return result;
  }

  private static LocalDate firstDate(String page) {
    Matcher matcher = FIRST_DATE.matcher(page);
    assertThat(matcher.find()).as("届け日の選択肢がある").isTrue();
    return LocalDate.parse(matcher.group(1));
  }

  /** C3 まで進んだ 1 人の得意先。時刻を決めたときは、その時刻の最も早い届け日を選ぶ。 */
  private final class Trip {

    private final EntryClient client = newClient();
    private final String entry;
    private final Map<String, String> fields = new LinkedHashMap<>();
    private final LocalDate deliveryDate;
    private final String token;

    private Trip(String name, OffsetDateTime when) {
      String bouquetId =
          registerBouquet(name + " " + UUID.randomUUID().toString().substring(0, 8), "5");
      entry = "/order?bouquetId=" + bouquetId;
      String page =
          when == null ? client.get(entry).body() : at(when, () -> client.get(entry)).body();
      deliveryDate = when == null ? LocalDate.now(JAPAN).plusDays(3) : firstDate(page);
      Map<String, String> sent = new LinkedHashMap<>(hiddenFields(page));
      sent.put("deliveryDate", deliveryDate.toString());
      sent.put("recipientName", "目印の届け先");
      sent.put("recipientAddress", "目印の住所");
      sent.put("recipientPhone", "000-0000-0011");
      sent.put("message", "");
      sent.put("customerName", "目印の注文者");
      sent.put("customerPhone", "000-0000-0012");
      sent.put("customerEmail", "");
      token = csrfIn(page);
      sent.put("_csrf", token);
      HttpResponse<String> confirmation =
          when == null
              ? client.post("/order/confirm", sent)
              : at(when, () -> client.post("/order/confirm", sent));
      assertThat(confirmation.body()).contains("action=\"/order/place\"");
      take(confirmation);
    }

    /** C2 の見えない欄と、この得意先が入れた値で、もう一度確認する。 */
    private void confirm(String entryPage) {
      Map<String, String> sent = new LinkedHashMap<>(hiddenFields(entryPage));
      for (String field :
          List.of(
              "deliveryDate",
              "recipientName",
              "recipientAddress",
              "recipientPhone",
              "message",
              "customerName",
              "customerPhone",
              "customerEmail")) {
        sent.put(field, fields.get(field));
      }
      sent.put("_csrf", client.csrf(entry));
      HttpResponse<String> confirmation = client.post("/order/confirm", sent);
      assertThat(confirmation.body()).contains("action=\"/order/place\"");
      take(confirmation);
    }

    private void take(HttpResponse<String> response) {
      fields.clear();
      fields.putAll(hiddenFields(response.body()));
    }

    private HttpResponse<String> place() {
      return client.post("/order/place", withToken());
    }

    private HttpResponse<String> edit(String purpose) {
      Map<String, String> sent = withToken();
      sent.put("purpose", purpose);
      return client.post("/order/edit", sent);
    }

    private Map<String, String> withToken() {
      Map<String, String> sent = new LinkedHashMap<>(fields);
      // 操作の確かめの値は前もって読んでおき、測る操作の中でほかの画面を開かない
      sent.put("_csrf", token);
      return sent;
    }
  }
}
