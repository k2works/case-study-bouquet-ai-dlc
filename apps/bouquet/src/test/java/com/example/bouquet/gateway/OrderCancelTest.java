package com.example.bouquet.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * 取り消しの POST（W51、BR43.2、BR43.3、BR43.5、BR45.5、BR45.6、BR47.1、BR47.2、SD50 から SD52、SD54、RD67、OD20 から
 * OD22）。
 */
@Tag("u9")
@DisplayName("受注の取り消しの POST")
class OrderCancelTest extends EntryTestApp {

  static final String CANCEL = "/staff/orders/cancel";
  private static final ZoneId TOKYO = ZoneId.of("Asia/Tokyo");
  private static final String UNREADABLE = "この受注は見つかりません。一覧から受注を選び直してください";
  private static final String FAULT = "受注を取り消せませんでした。もう一度お試しください";
  private static final Pattern INQUIRY = Pattern.compile("問い合わせの番号：([0-9a-z]{8})");

  /** 受け取る側の時計の時刻。過去にして、今日以降の受注を残さない（Q18）。 */
  private final OffsetDateTime now = OffsetDateTime.parse("2005-02-10T10:00:00+09:00");

  private final LocalDate shipping = now.toLocalDate().plusDays(4);
  private final String bouquetName = "取り消す花束 " + UUID.randomUUID().toString().substring(0, 8);
  private final String loginName = "cancel-post-" + UUID.randomUUID().toString().substring(0, 8);
  private EntryClient staff;
  private String bouquetId;
  private String list;

  @BeforeEach
  void logIn() {
    fixClock(now);
    SteppedMonotonicClock.STEP.set(null);
    bouquetId = registerBouquet(bouquetName, "5");
    staff = newClient();
    staff.login(loginName, registerStaff(loginName));
    list = "/staff/orders?shippingDate=" + shipping;
  }

  @AfterEach
  void stopStepping() {
    releaseClock();
    SteppedMonotonicClock.STEP.set(null);
  }

  @Test
  @DisplayName("取り消すと、送った一覧の選び方と受注番号に cancel=done を足した S2 に移り、done の行を 1 つ書く（BR43.2、BR45.5、OD20）")
  void cancelsAndMoves() {
    String number = placeOrder(bouquetId, shipping, now);
    String before = log();

    HttpResponse<String> answer = cancel(number);

    assertThat(answer.statusCode()).isEqualTo(303);
    assertThat(location(answer))
        .endsWith("/staff/orders?shippingDate=" + shipping + "&order=" + number + "&cancel=done");
    assertThat(statusOf(number)).isEqualTo("cancelled");
    assertThat(OrderCancelCheckTest.added(before, "op=cancelOrder kind=done order=" + number))
        .isEqualTo(1);
    assertThat(OrderCancelCheckTest.added(before, "op=cancelOrder")).isEqualTo(1);
  }

  @Test
  @DisplayName(
      "すでに取り消した受注は already、出荷日の当日の受注は tooLate、無い受注は notFound で移り、断りの行を 1 つずつ書く（BR43.3、OD20）")
  void refusesWithReason() {
    String cancelled = placeOrder(bouquetId, shipping, now);
    ordering.cancelOrder(cancelled, now);
    String onTheDay = placeOrder(bouquetId, now.toLocalDate(), now.minusDays(3));
    Map<String, String[]> cases = new LinkedHashMap<>();
    cases.put(cancelled, new String[] {"already", "alreadyCancelled"});
    cases.put(onTheDay, new String[] {"tooLate", "tooLate"});
    cases.put("A-9999", new String[] {"notFound", "notFound"});

    cases.forEach((number, expected) -> {
      String before = log();

      HttpResponse<String> answer = cancel(number);

      assertThat(answer.statusCode()).as(number).isEqualTo(303);
      assertThat(location(answer))
          .as(number)
          .endsWith("&order=" + number + "&cancel=" + expected[0]);
      assertThat(
              OrderCancelCheckTest.added(
                  before, "op=cancelOrder kind=refused reason=" + expected[1] + " order=" + number))
          .as(number)
          .isEqualTo(1);
    });
    assertThat(statusOf(onTheDay)).isEqualTo("accepted");
  }

  @ParameterizedTest
  @ValueSource(strings = {"none", "two", "B-1", "long", "newline"})
  @DisplayName("受注番号がないか読めないときは、取り消さずに 404 で一覧だけの S2 と知らせを示し、unreadable の断りの行を 1 つ書く（SD50、SD54）")
  void refusesUnreadableNumber(String kind) {
    String number = placeOrder(bouquetId, shipping, now);
    String sent =
        switch (kind) {
          case "B-1" -> "B-1";
          case "long" -> "A-" + "9".repeat(198);
          case "newline" -> number + "\nop=fake";
          default -> "";
        };
    List<String> orders =
        switch (kind) {
          case "none" -> List.of();
          case "two" -> List.of(number, number);
          default -> List.of(sent);
        };
    String before = log();

    HttpResponse<String> answer = staff.submit(list, CANCEL, fields(orders));

    assertThat(answer.statusCode()).isEqualTo(404);
    assertThat(answer.body())
        .contains("data-testid=\"cancel-notice\"><p>" + UNREADABLE + "</p></div>")
        .contains("data-testid=\"order-row\"")
        .doesNotContain("data-testid=\"order-detail\"");
    assertThat(
            OrderCancelCheckTest.added(
                before, "op=cancelOrder kind=refused reason=notFound order=unreadable"))
        .isEqualTo(1);
    if (!sent.isEmpty()) {
      assertThat(log().substring(before.length())).doesNotContain(sent).doesNotContain("B-1");
    }
    assertThat(statusOf(number)).isEqualTo("accepted");
  }

  @Test
  @DisplayName("取り消しが故障すると、500 で移らず、一覧と内容を読み直し、知らせに操作の場所を移して問い合わせの番号を示す。受注は変わらない（BR45.6、OD20、OD21）")
  void showsFault() {
    String number = placeOrder(bouquetId, shipping, now);
    String before = log();

    HttpResponse<String> answer = whileOrderCancelBreaks(() -> cancel(number));

    assertThat(answer.statusCode()).isEqualTo(500);
    String page = answer.body();
    assertThat(page)
        .containsPattern(
            "<div class=\"notice error\" tabindex=\"-1\" data-focus-on-load=\"true\" role=\"alert\" data-testid=\"cancel-notice\"><p>"
                + FAULT
                + "</p><p class=\"small\">問い合わせの番号：[0-9a-z]{8}</p></div>")
        .contains("data-testid=\"order-row\"")
        .contains("data-testid=\"order-cancel\"")
        .doesNotContain("data-testid=\"cancel-dialog\"");
    assertThat(statusOf(number)).isEqualTo("accepted");
    assertThat(OrderCancelCheckTest.added(before, "op=cancelOrder kind=fault")).isEqualTo(1);
    assertThat(faultLines(before, "cancelOrder", inquiry(page))).isEqualTo(1);
  }

  @Test
  @DisplayName("取り消しと一覧が一緒に故障すると、知らせを一覧の故障の文の前に置き、どの番号も同じ（OD21）")
  void showsFaultBeforeListFault() {
    String number = placeOrder(bouquetId, shipping, now);
    String csrf = staff.csrf(list);
    String before = log();

    HttpResponse<String> answer =
        whileOrderCancelBreaks(() -> whileOrderListBreaks(() -> cancelWith(csrf, number)));

    assertThat(answer.statusCode()).isEqualTo(500);
    String page = answer.body();
    assertThat(page.indexOf("data-testid=\"cancel-notice\""))
        .isGreaterThan(page.indexOf("<h1>受注一覧</h1>"))
        .isLessThan(page.indexOf("data-testid=\"orders-failed\""));
    assertThat(inquiries(page)).hasSize(2).containsOnly(inquiry(page));
    assertThat(faultLines(before, "cancelOrder", inquiry(page))).isEqualTo(1);
    assertThat(faultLines(before, "listOrders", inquiry(page))).isEqualTo(1);
  }

  @Test
  @DisplayName("取り消しと内容が一緒に故障すると、内容の場所に内容の故障の文を示し、どの番号も同じ（OD21）")
  void showsFaultWithDetailFault() {
    String number = placeOrder(bouquetId, shipping, now);
    String csrf = staff.csrf(list);
    String before = log();

    HttpResponse<String> answer =
        whileOrderCancelBreaks(() -> whileOrderReadingBreaks(() -> cancelWith(csrf, number)));

    assertThat(answer.statusCode()).isEqualTo(500);
    String page = answer.body();
    assertThat(page).contains("data-testid=\"order-detail-failed\"");
    assertThat(inquiries(page)).hasSize(2).containsOnly(inquiry(page));
    assertThat(faultLines(before, "cancelOrder", inquiry(page))).isEqualTo(1);
    assertThat(faultLines(before, "getOrder", inquiry(page))).isEqualTo(1);
  }

  /** before のあとに増えた、決まった操作の、決まった番号の故障の行の数。 */
  private static long faultLines(String before, String operation, String id) {
    return log()
        .substring(before.length())
        .lines()
        .filter(line -> line.contains("op=" + operation + " kind=fault"))
        .filter(line -> line.contains("id=" + id))
        .count();
  }

  @Test
  @DisplayName("10 秒ちょうどかかると時間の行を 1 つ書き、9.999 秒なら書かない。故障でも書く（OD22）")
  void recordsSlowCancel() {
    String quick = placeOrder(bouquetId, shipping, now);
    String slow = placeOrder(bouquetId, shipping, now);
    String broken = placeOrder(bouquetId, shipping, now);

    String before = log();
    SteppedMonotonicClock.STEP.set(Duration.ofMillis(9_999));
    cancel(quick);
    assertThat(OrderCancelCheckTest.added(before, "kind=slow")).isZero();

    before = log();
    SteppedMonotonicClock.STEP.set(Duration.ofMillis(10_000));
    cancel(slow);
    assertThat(
            OrderCancelCheckTest.added(
                before,
                "op=cancelOrder kind=slow elapsedMillis=10000 result=cancelled order=" + slow))
        .isEqualTo(1);

    before = log();
    whileOrderCancelBreaks(() -> cancel(broken));
    assertThat(OrderCancelCheckTest.added(before, "op=cancelOrder kind=fault")).isEqualTo(1);
    assertThat(
            OrderCancelCheckTest.added(
                before,
                "op=cancelOrder kind=slow elapsedMillis=10000 result=fault order=" + broken))
        .isEqualTo(1);
  }

  @Test
  @DisplayName("架空の名前、住所、電話番号、花束の名前、ログイン名が、記録と移る先のアドレスにない（SD54、NFR8.17）")
  void keepsPersonalDataOut() {
    String number = placeOrder(bouquetId, shipping, now);
    String before = log();

    HttpResponse<String> answer = cancel(number);

    String written = log().substring(before.length());
    for (String secret :
        List.of(
            "見本 一郎",
            "架空県見本市 1-2-3",
            "000-0000-0000",
            "見本 花子",
            "000-0000-0001",
            bouquetName,
            loginName)) {
      assertThat(written).as(secret).doesNotContain(secret);
      assertThat(location(answer)).as(secret).doesNotContain(secret);
    }
  }

  private HttpResponse<String> cancel(String number) {
    return staff.submit(list, CANCEL, fields(List.of(number)));
  }

  /** 先に読んだ CSRF の値で送る。一覧を壊している間に、値を読むための一覧を開かないため。 */
  private HttpResponse<String> cancelWith(String csrf, String number) {
    return staff.postInOrder(CANCEL, csrf, fields(List.of(number)));
  }

  private String[] fields(List<String> orders) {
    List<String> fields = new ArrayList<>();
    for (String order : orders) {
      fields.add("order");
      fields.add(order);
    }
    fields.addAll(
        List.of(
            "scope",
            "upcoming",
            "deliveryDate",
            "",
            "shippingDate",
            shipping.toString(),
            "page",
            "1"));
    return fields.toArray(String[]::new);
  }

  private static String inquiry(String page) {
    Matcher found = INQUIRY.matcher(page);
    assertThat(found.find()).isTrue();
    return found.group(1);
  }

  private static List<String> inquiries(String page) {
    Matcher found = INQUIRY.matcher(page);
    List<String> all = new ArrayList<>();
    while (found.find()) {
      all.add(found.group(1));
    }
    return all;
  }

  private String statusOf(String number) {
    return database
        .sql("SELECT status FROM orders WHERE order_number = :number")
        .param("number", number)
        .query(String.class)
        .single();
  }
}
