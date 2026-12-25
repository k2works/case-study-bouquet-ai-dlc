package com.example.bouquet.gateway;

import static com.example.bouquet.gateway.EntryClient.hiddenFields;
import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

@Tag("u4")
@DisplayName("確定の受け付けの記録（OD9 から OD11、NFR8.7、NFR11.19 から NFR11.21）")
class PlacementRecordsTest extends EntryTestApp {

  /** 記録に出てはならない、目印の架空の値。 */
  private static final List<String> MARKS =
      List.of("目印の届け先", "目印の住所", "000-0000-0011", "目印の注文者", "000-0000-0012", "mark@example.com");

  private final LocalDate today = LocalDate.now(ZoneId.of("Asia/Tokyo"));

  @AfterEach
  void useRealTime() {
    SteppedMonotonicClock.STEP.set(null);
  }

  @Test
  @Tag("u8")
  @DisplayName("3 つの断りで情報の行が 1 行ずつあり、最後は channel=web。invalidInput の行と故障の行はない（OD9、OD17）")
  void recordsEachRefusalOnce() {
    Trip price = new Trip("記録で値上げする花束");
    update("UPDATE bouquet SET price = 6000 WHERE bouquet_id = :id", price.bouquetId);
    Trip hidden = new Trip("記録で隠す花束");
    update("UPDATE bouquet SET listed = FALSE WHERE bouquet_id = :id", hidden.bouquetId);
    Trip date = new Trip("記録で日が過ぎる花束");
    date.fields.put("deliveryDate", today.plusDays(1).toString());
    Trip invalid = new Trip("記録で誤る花束");
    invalid.fields.put("recipientPhone", "123");

    String written =
        writtenDuring(() -> {
          price.place();
          hidden.place();
          date.place();
          return invalid.place();
        });

    assertThat(
            lines(
                written,
                "INFO .*op=placeOrder kind=refused reason=quoteChanged bouquet="
                    + price.bouquetId
                    + " channel=web$"))
        .isEqualTo(1);
    assertThat(
            lines(
                written,
                "INFO .*op=placeOrder kind=refused reason=notOrderable bouquet="
                    + hidden.bouquetId
                    + " channel=web$"))
        .isEqualTo(1);
    assertThat(
            lines(
                written,
                "INFO .*op=placeOrder kind=refused reason=deliveryDateOutOfRange bouquet="
                    + date.bouquetId
                    + " channel=web$"))
        .isEqualTo(1);
    assertThat(written).doesNotContain(invalid.bouquetId, "kind=fault");
  }

  static List<String> unreadableIds() {
    return List.of("a\nb", "x".repeat(200), "000-0000-0011", "目印の名前");
  }

  @ParameterizedTest
  @MethodSource("unreadableIds")
  @DisplayName("見えない欄の花束の番号が決まった形でなければ、記録には unreadable だけが出る（OD9、SD28）")
  void hidesUnreadableBouquetId(String sent) {
    Trip trip = new Trip("番号を書き換える花束 " + sent.length());
    trip.fields.put("bouquetId", sent);

    String written = writtenDuring(trip::place);

    assertThat(written)
        .contains("op=placeOrder kind=refused reason=notOrderable bouquet=unreadable");
    assertThat(written).doesNotContain(sent);
  }

  @Test
  @DisplayName("かかった時間が 9,999 ミリ秒なら行がなく、10,000 ミリ秒なら注意の行がある（OD10、Q3）")
  void recordsSlowPlacement() {
    Trip quick = new Trip("9,999 ミリ秒の花束");
    SteppedMonotonicClock.STEP.set(Duration.ofMillis(9_999));
    String notSlow = writtenDuring(quick::place);
    Trip slow = new Trip("10,000 ミリ秒の花束");
    SteppedMonotonicClock.STEP.set(Duration.ofMillis(10_000));
    String written = writtenDuring(slow::place);

    assertThat(notSlow).doesNotContain("kind=slow");
    assertThat(written)
        .containsPattern(
            "WARN .*op=placeOrder kind=slow elapsedMillis=10000 result=placed order=A-\\d{4}");
  }

  @Test
  @DisplayName("故障のときと断りのときも、かかった時間を測り、答えの名前を書く（OD10）")
  void recordsSlowFaultAndRefusal() {
    Trip fault = new Trip("遅れて故障する花束");
    Trip hidden = new Trip("遅れて隠す花束");
    update("UPDATE bouquet SET listed = FALSE WHERE bouquet_id = :id", hidden.bouquetId);
    SteppedMonotonicClock.STEP.set(Duration.ofMillis(12_345));

    String written =
        writtenDuring(() -> {
          whileOrderSavingBreaks(fault::place);
          return hidden.place();
        });

    assertThat(written)
        .contains(
            "op=placeOrder kind=slow elapsedMillis=12345 result=fault",
            "op=placeOrder kind=slow elapsedMillis=12345 result=notOrderable");
  }

  @Test
  @Tag("u8")
  @DisplayName("受注ができたときと、送り直しのときの印が付き、最後は channel=web（OD11、OD17）")
  void recordsResentPlacement() {
    Trip trip = new Trip("記録で送り直す花束");
    Map<String, String> first = new LinkedHashMap<>(trip.fields);

    String written =
        writtenDuring(() -> {
          trip.place();
          trip.fields.clear();
          trip.fields.putAll(first);
          return trip.place();
        });

    assertThat(written)
        .containsPattern("op=placeOrder kind=done order=A-\\d{4} channel=web\\R")
        .containsPattern("op=placeOrder kind=done order=A-\\d{4} resent=true channel=web\\R");
  }

  @Test
  @Tag("u8")
  @DisplayName(
      "C3 からの確定の行は、どの結果でも 1 行ずつ増え、最後が channel=web。C2 の確認と戻る操作の行には付かない（BR42.1、OD17、NFR11.28、NFR11.29）")
  void marksEveryPlacementLineWithChannel() {
    Trip placed = new Trip("経路で受け付ける花束");
    Map<String, String> first = new LinkedHashMap<>(placed.fields);
    Trip price = new Trip("経路で値上げする花束");
    update("UPDATE bouquet SET price = 6000 WHERE bouquet_id = :id", price.bouquetId);
    Trip hidden = new Trip("経路で隠す花束");
    update("UPDATE bouquet SET listed = FALSE WHERE bouquet_id = :id", hidden.bouquetId);
    Trip date = new Trip("経路で日が過ぎる花束");
    date.fields.put("deliveryDate", today.plusDays(1).toString());
    Trip fault = new Trip("経路で故障する花束");
    Trip slow = new Trip("経路で遅れる花束");
    Trip slowFault = new Trip("経路で遅れて故障する花束");
    Trip malformed = new Trip("経路で印を壊す花束");
    malformed.fields.put("submissionKey", "x");

    String written =
        writtenDuring(() -> {
          placed.place();
          placed.fields.clear();
          placed.fields.putAll(first);
          placed.fields.put("recipientName", "直した届け先");
          placed.place();
          price.place();
          hidden.place();
          date.place();
          whileOrderSavingBreaks(fault::place);
          SteppedMonotonicClock.STEP.set(Duration.ofMillis(10_000));
          slow.place();
          whileOrderSavingBreaks(slowFault::place);
          SteppedMonotonicClock.STEP.set(null);
          return malformed.place();
        });

    List<String> placements =
        written.lines().filter(line -> line.contains("op=placeOrder ")).toList();
    // 受け付け 2、断り 3、故障 1、時間がかかった受け付け 2（done と slow）、
    // 時間がかかった故障 2（fault と slow）、形の違う印 1
    assertThat(placements).hasSize(11).allMatch(line -> line.endsWith(" channel=web"));
    assertThat(lines(written, "op=placeOrder kind=done order=A-\\d{4} channel=web$")).isEqualTo(2);
    assertThat(lines(written, "kind=done order=A-\\d{4} resent=true differs=true channel=web$"))
        .isEqualTo(1);
    assertThat(lines(written, "kind=refused reason=\\w+ bouquet=\\S+ channel=web$")).isEqualTo(3);
    assertThat(lines(written, "kind=fault .* channel=web$")).isEqualTo(2);
    assertThat(lines(written, "kind=slow elapsedMillis=\\d+ result=fault channel=web$"))
        .isEqualTo(1);
    assertThat(
            lines(
                written, "kind=slow elapsedMillis=\\d+ result=placed order=A-\\d{4} channel=web$"))
        .isEqualTo(1);
    assertThat(lines(written, "kind=malformed fields=submissionKey channel=web$")).isEqualTo(1);

    Trip check = new Trip("経路で確かめ直す花束");
    check.fields.put("submissionKey", "x");
    String others =
        writtenDuring(() -> {
          check.confirm();
          return check.edit();
        });
    assertThat(others)
        .containsPattern("op=checkOrder kind=malformed fields=submissionKey\\R")
        .containsPattern("op=editOrder kind=malformed fields=submissionKey\\R")
        .doesNotContain("channel=");
  }

  @Test
  @DisplayName("誤り、戻る操作、4 つの断り、保存できなかった、時間がかかった、のどれでも、目印の値はアドレスにも記録にも出ない（NFR8.7）")
  void keepsMarksOutOfRecords() {
    Trip invalid = new Trip("目印で誤る花束");
    invalid.fields.put("recipientPhone", "123");
    Trip edit = new Trip("目印で戻る花束");
    Trip price = new Trip("目印で値上げする花束");
    update("UPDATE bouquet SET price = 6000 WHERE bouquet_id = :id", price.bouquetId);
    Trip hidden = new Trip("目印で隠す花束");
    update("UPDATE bouquet SET listed = FALSE WHERE bouquet_id = :id", hidden.bouquetId);
    Trip date = new Trip("目印で日が過ぎる花束");
    date.fields.put("deliveryDate", today.plusDays(1).toString());
    Trip fault = new Trip("目印で故障する花束");
    Trip slow = new Trip("目印で遅れる花束");

    List<HttpResponse<String>> responses = new java.util.ArrayList<>();
    String written =
        writtenDuring(() -> {
          responses.add(invalid.place());
          responses.add(edit.edit());
          responses.add(price.place());
          responses.add(hidden.place());
          responses.add(date.place());
          responses.add(whileOrderSavingBreaks(fault::place));
          SteppedMonotonicClock.STEP.set(Duration.ofMillis(10_000));
          responses.add(slow.place());
          return responses.getLast();
        });

    assertThat(written).doesNotContain(MARKS);
    assertThat(responses)
        .allSatisfy(response -> {
          assertThat(response.uri().toString()).doesNotContain(MARKS);
          assertThat(response.headers().firstValue("Location").orElse("")).doesNotContain(MARKS);
        });
  }

  private void update(String sql, String bouquetId) {
    database.sql(sql).param("id", bouquetId).update();
  }

  /** 操作の間に、記録に書き足された行。 */
  private static String writtenDuring(Supplier<HttpResponse<String>> operation) {
    int before = log().length();
    operation.get();
    return log().substring(before);
  }

  private static long lines(String written, String pattern) {
    Pattern line = Pattern.compile(pattern);
    return written.lines().filter(each -> line.matcher(each).find()).count();
  }

  /** C3 まで進んだ 1 人の得意先。fields は、次に送る C3 の見えない欄の値。 */
  private final class Trip {

    private final EntryClient client = newClient();
    private final String bouquetId;
    private final String entry;
    private final Map<String, String> fields = new LinkedHashMap<>();

    private Trip(String name) {
      bouquetId = registerBouquet(name + " " + UUID.randomUUID().toString().substring(0, 8), "5");
      entry = "/order?bouquetId=" + bouquetId;
      Map<String, String> sent = new LinkedHashMap<>(hiddenFields(client.get(entry).body()));
      sent.put("deliveryDate", today.plusDays(3).toString());
      sent.put("recipientName", MARKS.get(0));
      sent.put("recipientAddress", MARKS.get(1));
      sent.put("recipientPhone", MARKS.get(2));
      sent.put("message", "");
      sent.put("customerName", MARKS.get(3));
      sent.put("customerPhone", MARKS.get(4));
      sent.put("customerEmail", MARKS.get(5));
      sent.put("_csrf", client.csrf(entry));
      HttpResponse<String> confirmation = client.post("/order/confirm", sent);
      assertThat(confirmation.body()).contains("action=\"/order/place\"");
      fields.putAll(hiddenFields(confirmation.body()));
    }

    private HttpResponse<String> place() {
      return client.post("/order/place", withToken());
    }

    private HttpResponse<String> confirm() {
      return client.post("/order/confirm", withToken());
    }

    private HttpResponse<String> edit() {
      Map<String, String> sent = withToken();
      sent.put("purpose", "edit");
      return client.post("/order/edit", sent);
    }

    private Map<String, String> withToken() {
      Map<String, String> sent = new LinkedHashMap<>(fields);
      sent.put("_csrf", client.csrf("/staff/login"));
      return sent;
    }
  }
}
