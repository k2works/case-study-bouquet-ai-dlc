package com.example.bouquet.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.ordering.application.OrderChannel;
import com.example.bouquet.ordering.application.OrderCheckResult;
import com.example.bouquet.ordering.application.OrderInput;
import com.example.bouquet.ordering.application.PlacementResult;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** S2 の内容の 3 つの状態と、取り消しの目印（W49、BR44.1、BR44.4、BR45.1、BR45.2、BR45.7、AC7.1.3、AC7.1.4）。 */
@Tag("u9")
@DisplayName("S2 の取り消しの状態と目印")
class OrderCancelDeskTest extends EntryTestApp {

  private static final ZoneId TOKYO = ZoneId.of("Asia/Tokyo");
  private static final String TOO_LATE = "出荷日の前日を過ぎたため、取り消せません";
  private static final String CANCELLED = "この受注は取り消しました";
  private static final Pattern BUTTON = Pattern.compile("data-testid=\"order-cancel\"");

  /** 受け取る側の時計の時刻。過去にして、今日以降の受注を残さない（Q18）。 */
  private final OffsetDateTime now = OffsetDateTime.parse("2005-04-10T10:00:00+09:00");

  private final LocalDate today = now.toLocalDate();
  private EntryClient staff;
  private String bouquetId;

  @AfterEach
  void release() {
    releaseClock();
  }

  @BeforeEach
  void logIn() {
    fixClock(now);
    bouquetId = registerBouquet("取り消しを見る花束 " + UUID.randomUUID().toString().substring(0, 8), "5");
    staff = newClient();
    String name = "cancel-desk-" + UUID.randomUUID().toString().substring(0, 8);
    staff.login(name, registerStaff(name));
  }

  @Test
  @DisplayName(
      "取り消せる受注の内容に、見出しのそばの「この受注を取り消す」を置き、受注番号と一覧の選び方を見えない欄で送る。アドレスに受注番号を入れない（BR45.1、BR45.2）")
  void offersCancelButton() {
    LocalDate shipping = today.plusDays(4);
    String number = placeOrder(bouquetId, shipping, now);

    String page = staff.get("/staff/orders?shippingDate=" + shipping + "&order=" + number).body();

    String form = cancelForm(page);
    assertThat(form)
        .contains("method=\"post\"")
        .contains("action=\"/staff/orders/cancel-check\"")
        .doesNotContain("action=\"/staff/orders/cancel-check?")
        .containsPattern("name=\"_csrf\"")
        .containsPattern(hidden("order", number))
        .containsPattern(hidden("scope", "upcoming"))
        .containsPattern(hidden("deliveryDate", ""))
        .containsPattern(hidden("shippingDate", shipping.toString()))
        .containsPattern(hidden("page", "1"))
        .containsPattern(
            "<button [^>]*class=\"button danger\"[^>]*data-testid=\"order-cancel\"[^>]*>この受注を取り消す</button>");
    assertThat(page.indexOf("data-testid=\"order-detail-heading\""))
        .isLessThan(page.indexOf("data-testid=\"order-cancel\""))
        .isGreaterThan(-1);
    assertThat(page.indexOf("data-testid=\"order-cancel\""))
        .isLessThan(page.indexOf("<h3>受注</h3>"));
    assertThat(page).doesNotContain(TOO_LATE).doesNotContain(CANCELLED);
    assertThat(page).doesNotContain("data-testid=\"order-cancelled-at\"");
  }

  @Test
  @DisplayName("出荷日の当日の受注と過去の範囲の受注は、ボタンの代わりに理由の文を示す（BR45.1、AC7.1.3）")
  void explainsTooLate() {
    String onTheDay = placeOrder(bouquetId, today, now.minusDays(3));
    String past = placeOrder(bouquetId, today.minusDays(2), now.minusDays(5));

    for (String address :
        new String[] {
          "/staff/orders?shippingDate=" + today + "&order=" + onTheDay,
          "/staff/orders?scope=past&shippingDate=" + today.minusDays(2) + "&order=" + past
        }) {
      String page = staff.get(address).body();

      assertThat(BUTTON.matcher(page).find()).as(address).isFalse();
      assertThat(page)
          .as(address)
          .containsPattern("<p [^>]*data-testid=\"order-cancel-state\"[^>]*>" + TOO_LATE + "</p>")
          .doesNotContain("data-testid=\"order-cancelled-at\"");
    }
  }

  @Test
  @DisplayName("取り消した受注は、ボタンの代わりに「この受注は取り消しました」と、目印のあとに取り消した日時を示し、元に戻すボタンもない（BR45.1、AC7.1.4）")
  void showsCancelledOrder() {
    LocalDate shipping = today.plusDays(4);
    String number = placeOrder(bouquetId, shipping, now);
    ordering.cancelOrder(number, now);

    String page = staff.get("/staff/orders?shippingDate=" + shipping + "&order=" + number).body();

    assertThat(BUTTON.matcher(page).find()).isFalse();
    assertThat(page)
        .containsPattern("<p [^>]*data-testid=\"order-cancel-state\"[^>]*>" + CANCELLED + "</p>")
        .containsPattern(
            "<div><dt>目印</dt><dd>[^\\n]*</dd></div>\\s*<div><dt>取り消した日時</dt><dd data-testid=\"order-cancelled-at\">"
                + DateTimeFormatter.ofPattern("M/d HH:mm").format(now)
                + "</dd></div>")
        .doesNotContain("元に戻す");
  }

  @Test
  @DisplayName("取り消した WEB の受注は「取り消し」、取り消した電話の受注は「電話、取り消し」の目印。受け付けた受注は今のまま（BR44.4、BR45.7）")
  void marksCancelledOrders() {
    LocalDate shipping = today.plusDays(5);
    String webCancelled = placeOrder(bouquetId, shipping, now);
    String phoneCancelled = placePhone(shipping);
    String webAccepted = placeOrder(bouquetId, shipping, now);
    String phoneAccepted = placePhone(shipping);
    ordering.cancelOrder(webCancelled, now);
    ordering.cancelOrder(phoneCancelled, now);
    String list = "/staff/orders?shippingDate=" + shipping;

    String page = staff.get(list + "&order=" + phoneCancelled).body();

    assertThat(markOf(page, webCancelled)).isEqualTo("<span class=\"status-mark\">取り消し</span>");
    assertThat(markOf(page, phoneCancelled))
        .isEqualTo(
            "<span class=\"channel-mark\">電話</span>、<span class=\"status-mark\">取り消し</span>");
    assertThat(markOf(page, webAccepted)).isEmpty();
    assertThat(markOf(page, phoneAccepted)).isEqualTo("<span class=\"channel-mark\">電話</span>");
    assertThat(page)
        .contains(
            "<dt>目印</dt><dd><span class=\"channel-mark\">電話</span>、<span class=\"status-mark\">取り消し</span></dd>");
    assertThat(staff.get(list + "&order=" + webCancelled).body())
        .contains("<dt>目印</dt><dd><span class=\"status-mark\">取り消し</span></dd>");
    assertThat(staff.get(list + "&order=" + webAccepted).body()).contains("<dt>目印</dt><dd></dd>");
  }

  @Test
  @DisplayName("件数の文は、取り消した受注も数えて変わらない（BR44.1）")
  void keepsCount() {
    LocalDate shipping = today.plusDays(6);
    String number = placeOrder(bouquetId, shipping, now);
    placeOrder(bouquetId, shipping, now);
    String list = "/staff/orders?shippingDate=" + shipping;
    String before = countOf(staff.get(list).body());

    ordering.cancelOrder(number, now);

    assertThat(countOf(staff.get(list).body())).isEqualTo(before).isEqualTo("条件に合う受注：2 件");
  }

  private String placePhone(LocalDate shipping) {
    OrderInput input =
        new OrderInput(
            bouquetId,
            shipping.plusDays(1).toString(),
            new OrderInput.RecipientInput("見本 電話", "架空県見本市 4-5-6", "000-0000-0002"),
            "",
            new OrderInput.CustomerInput("見本 受付", "000-0000-0003", ""));
    OrderCheckResult checked = ordering.checkOrder(input, now);
    assertThat(checked).isInstanceOf(OrderCheckResult.Ok.class);
    PlacementResult placed =
        ordering.placeOrder(
            input,
            ((OrderCheckResult.Ok) checked).quote(),
            UUID.randomUUID().toString().replace("-", ""),
            OrderChannel.PHONE,
            now);
    assertThat(placed).isInstanceOf(PlacementResult.Placed.class);
    return ((PlacementResult.Placed) placed).orderNumber();
  }

  /** 取り消しのボタンを持つフォーム。なければ失敗にする。 */
  private static String cancelForm(String page) {
    Matcher form =
        Pattern.compile(
                "<form [^>]*data-testid=\"order-cancel-form\"[^>]*>.*?</form>", Pattern.DOTALL)
            .matcher(page);
    assertThat(form.find()).as("取り消しのフォームがある").isTrue();
    return form.group();
  }

  private static String hidden(String name, String value) {
    return "<input type=\"hidden\" name=\"" + name + "\" value=\"" + Pattern.quote(value) + "\"";
  }

  /** 一覧の行の目印の欄の中身。行がなければ失敗にする。 */
  private static String markOf(String page, String number) {
    Matcher row =
        Pattern.compile(
                Pattern.quote(number)
                    + "</a></th>(?:(?!</tr>).)*?<td data-testid=\"order-mark\">(.*?)</td>",
                Pattern.DOTALL)
            .matcher(page);
    assertThat(row.find()).as("一覧に " + number + " の行がある").isTrue();
    return row.group(1);
  }

  private static String countOf(String page) {
    Matcher count = Pattern.compile("data-testid=\"order-count\">([^<]*)<").matcher(page);
    assertThat(count.find()).isTrue();
    return count.group(1);
  }
}
