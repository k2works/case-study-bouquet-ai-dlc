package com.example.bouquet.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * 取り消しの確かめの
 * POST（W50、BR45.3、BR45.4、BR45.9、BR47.1、BR47.2、SD50、SD52、RD72、RD75、NFR7.40、NFR7.41、NFR8.17）。
 */
@Tag("u9")
@DisplayName("取り消しの確かめ")
class OrderCancelCheckTest extends EntryTestApp {

  static final String CHECK = "/staff/orders/cancel-check";
  private static final ZoneId TOKYO = ZoneId.of("Asia/Tokyo");
  private static final String UNREADABLE = "この受注は見つかりません。一覧から受注を選び直してください";
  private static final Pattern FOCUS = Pattern.compile("data-focus-on-load");

  /** 受け取る側の時計の時刻。過去にして、今日以降の受注を残さない（Q18）。 */
  private final OffsetDateTime now = OffsetDateTime.parse("2005-01-10T10:00:00+09:00");

  private final LocalDate shipping = now.toLocalDate().plusDays(4);
  private final String bouquetName = "確かめる花束 " + UUID.randomUUID().toString().substring(0, 8);
  private EntryClient staff;
  private String bouquetId;
  private String list;

  @BeforeEach
  void logIn() {
    fixClock(now);
    bouquetId = registerBouquet(bouquetName, "5");
    staff = newClient();
    String name = "cancel-check-" + UUID.randomUUID().toString().substring(0, 8);
    staff.login(name, registerStaff(name));
    list = "/staff/orders?shippingDate=" + shipping;
  }

  @AfterEach
  void release() {
    releaseClock();
  }

  @Test
  @DisplayName("取り消せる受注なら、同じ一覧と内容に確認の窓を開く。操作の場所は窓の「取り消さずに戻る」で、ほかに移す印はない（BR45.3、RD72、RD75）")
  void opensDialog() {
    String number = placeOrder(bouquetId, shipping, now);
    String before = log();

    HttpResponse<String> answer = check(number);

    assertThat(answer.statusCode()).isEqualTo(200);
    assertThat(answer.headers().firstValue("Cache-Control"))
        .hasValueSatisfying(value -> assertThat(value).contains("no-store"));
    String page = answer.body();
    assertThat(page)
        .containsPattern(
            "<dialog [^>]*open[^>]*aria-labelledby=\"cancel-dialog-heading\"[^>]*aria-describedby=\"cancel-dialog-text\"[^>]*data-opens-now[^>]*data-returns-focus-to=\"order-cancel\"[^>]*data-testid=\"cancel-dialog\"")
        .contains("<h2 id=\"cancel-dialog-heading\">受注を取り消しますか</h2>")
        .contains(
            number
                + "　"
                + bouquetName
                + "（出荷日 "
                + DateTimeFormatter.ofPattern("M/d（E）", Locale.JAPANESE).format(shipping)
                + "）")
        .contains("取り消すと、元に戻せません。在庫推移の出庫予定からも除かれます")
        .containsPattern(
            "<button type=\"button\" class=\"button\" autofocus data-closes-dialog data-testid=\"cancel-back\">取り消さずに戻る</button>")
        .containsPattern(
            "<button type=\"submit\" class=\"button danger-fill\" formaction=\"/staff/orders/cancel\" data-testid=\"cancel-confirm\" data-sending=\"取り消しています…\">はい、取り消す</button>")
        .contains("data-testid=\"order-detail\"")
        .contains("data-testid=\"order-row\"");
    assertThat(FOCUS.matcher(page).find()).isFalse();
    assertThat(log()).isEqualTo(before);
    assertThat(statusOf(number)).isEqualTo("accepted");
  }

  @Test
  @DisplayName("期限を過ぎた受注と取り消した受注は、窓を開かず、内容の取り消しの文に操作の場所を移す（BR45.4）")
  void explainsWithoutDialog() {
    String onTheDay = placeOrder(bouquetId, now.toLocalDate(), now.minusDays(3));
    String cancelled = placeOrder(bouquetId, shipping, now);
    ordering.cancelOrder(cancelled, now);

    for (String number : new String[] {onTheDay, cancelled}) {
      HttpResponse<String> answer = check(number);

      assertThat(answer.statusCode()).as(number).isEqualTo(200);
      assertThat(answer.body())
          .as(number)
          .doesNotContain("<dialog class=\"dialog\" id=\"cancel-dialog\"")
          .containsPattern(
              "<p [^>]*data-focus-on-load=\"true\"[^>]*data-testid=\"order-cancel-state\"");
    }
  }

  @Test
  @DisplayName("形は正しいが無い受注番号は、404 で「この受注は見つかりません」に操作の場所を移す")
  void refusesMissingOrder() {
    HttpResponse<String> answer = check("A-9999");

    assertThat(answer.statusCode()).isEqualTo(404);
    assertThat(answer.body())
        .containsPattern("<p [^>]*data-focus-on-load=\"true\"[^>]*data-testid=\"order-not-found\"")
        .doesNotContain("data-testid=\"cancel-dialog\"");
  }

  @ParameterizedTest
  @ValueSource(strings = {"none", "two", "B-1", "long", "symbol", "newline"})
  @DisplayName("受注番号がないか読めないときは、404 で送った選び方の一覧だけを示し、知らせに操作の場所を移す。送った値は画面と記録に出ない（BR45.9、SD50、SD52）")
  void refusesUnreadableNumber(String kind) {
    String number = placeOrder(bouquetId, shipping, now);
    String before = log();
    String sent =
        switch (kind) {
          case "B-1" -> "B-1";
          case "long" -> "A-" + "9".repeat(198);
          case "symbol" -> "A-00<12>";
          case "newline" -> "A-0012\nop=fake";
          default -> "";
        };
    String[] fields =
        switch (kind) {
          case "none" -> listFields();
          case "two" -> withOrder(number, number);
          default -> withOrder(sent);
        };

    HttpResponse<String> answer = staff.submit(list, CHECK, fields);

    assertThat(answer.statusCode()).isEqualTo(404);
    String page = answer.body();
    assertThat(page)
        .containsPattern(
            "<div class=\"notice info\" tabindex=\"-1\" data-focus-on-load=\"true\" role=\"status\" data-testid=\"cancel-notice\"><p>"
                + UNREADABLE
                + "</p></div>")
        .contains("data-testid=\"order-row\"")
        .doesNotContain("data-testid=\"order-detail\"")
        .doesNotContain("data-testid=\"cancel-dialog\"");
    if (!sent.isEmpty()) {
      assertThat(page).doesNotContain(sent).doesNotContain("A-00&lt;12&gt;");
    }
    assertThat(log()).isEqualTo(before);
    assertThat(statusOf(number)).isEqualTo("accepted");
  }

  @Test
  @DisplayName("一覧を読めないときは 500 で窓を開かず、一覧の故障の文に操作の場所を移し、故障の行を 1 つ書く（BR45.4、RD75）")
  void showsListFault() {
    String number = placeOrder(bouquetId, shipping, now);
    String before = log();

    String csrf = staff.csrf(list);
    HttpResponse<String> answer =
        whileOrderListBreaks(() -> staff.postInOrder(CHECK, csrf, withOrder(number)));

    assertThat(answer.statusCode()).isEqualTo(500);
    assertThat(answer.body())
        .containsPattern("<div [^>]*data-focus-on-load=\"true\"[^>]*data-testid=\"orders-failed\"")
        .doesNotContain("data-testid=\"cancel-dialog\"");
    assertThat(added(before, "op=listOrders kind=fault")).isEqualTo(1);
    assertThat(statusOf(number)).isEqualTo("accepted");
  }

  @Test
  @DisplayName("内容を読めないときは 500 で一覧を示したまま、内容の故障の文に操作の場所を移し、故障の行を 1 つ書く（BR45.4、RD75）")
  void showsDetailFault() {
    String number = placeOrder(bouquetId, shipping, now);
    String before = log();

    String csrf = staff.csrf(list);
    HttpResponse<String> answer =
        whileOrderReadingBreaks(() -> staff.postInOrder(CHECK, csrf, withOrder(number)));

    assertThat(answer.statusCode()).isEqualTo(500);
    assertThat(answer.body())
        .contains("data-testid=\"order-row\"")
        .containsPattern(
            "<div [^>]*data-focus-on-load=\"true\"[^>]*data-testid=\"order-detail-failed\"")
        .doesNotContain("data-testid=\"cancel-dialog\"");
    assertThat(added(before, "op=getOrder kind=fault")).isEqualTo(1);
    assertThat(statusOf(number)).isEqualTo("accepted");
  }

  @Test
  @DisplayName("2 つのアドレスの GET は、何も読まず、記録せずに、受注一覧に移る（RD67）")
  void movesGetToList() {
    String before = log();

    for (String address : new String[] {CHECK, "/staff/orders/cancel"}) {
      HttpResponse<String> answer = staff.get(address + "?order=A-0001");

      assertThat(answer.statusCode()).as(address).isEqualTo(303);
      assertThat(location(answer)).as(address).endsWith("/staff/orders");
    }
    assertThat(log()).isEqualTo(before);
  }

  @Test
  @DisplayName("ログインしていないと S1 に移り、CSRF の値がないか違うと 403 で、どれも受注が変わらない（NFR7.40、NFR7.41）")
  void refusesWithoutLoginOrToken() {
    String number = placeOrder(bouquetId, shipping, now);
    Map<String, String> fields = new LinkedHashMap<>();
    fields.put("order", number);

    for (String address : new String[] {CHECK, "/staff/orders/cancel"}) {
      HttpResponse<String> anonymous = newClient().post(address, fields);
      assertThat(anonymous.statusCode()).as(address).isIn(303, 403);
      if (anonymous.statusCode() == 303) {
        assertThat(location(anonymous)).as(address).contains("/staff/login");
      }
      assertThat(staff.post(address, fields).statusCode()).as(address).isEqualTo(403);
      Map<String, String> wrong = new LinkedHashMap<>(fields);
      wrong.put("_csrf", "wrong-token");
      assertThat(staff.post(address, wrong).statusCode()).as(address).isEqualTo(403);
    }
    assertThat(statusOf(number)).isEqualTo("accepted");
  }

  private HttpResponse<String> check(String number) {
    return staff.submit(list, CHECK, withOrder(number));
  }

  /** 受注番号の欄を orders の数だけ並べ、一覧の選び方を足す。 */
  private String[] withOrder(String... orders) {
    List<String> fields = new ArrayList<>();
    for (String order : orders) {
      fields.add("order");
      fields.add(order);
    }
    fields.addAll(List.of(listFields()));
    return fields.toArray(String[]::new);
  }

  private String[] listFields() {
    return new String[] {
      "scope", "upcoming", "deliveryDate", "", "shippingDate", shipping.toString(), "page", "1"
    };
  }

  private String statusOf(String number) {
    return database
        .sql("SELECT status FROM orders WHERE order_number = :number")
        .param("number", number)
        .query(String.class)
        .single();
  }

  /** 記録のファイルに、before のあとで増えた、決まった文字を含む行の数。 */
  static long added(String before, String text) {
    return log().substring(before.length()).lines().filter(line -> line.contains(text)).count();
  }
}
