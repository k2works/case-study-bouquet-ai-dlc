package com.example.bouquet.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bouquet.ordering.application.OrderChannel;
import com.example.bouquet.ordering.application.OrderCheckResult;
import com.example.bouquet.ordering.application.OrderInput;
import com.example.bouquet.ordering.application.PlacementResult;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** S2 の電話の注文の知らせ、目印、入力の画面へのボタン（W48、BR39.4、BR39.8、BR40.3、BR41.1、BR41.2）。 */
@Tag("u8")
@DisplayName("S2 の電話の注文の知らせと目印")
class PhoneOrderDeskTest extends EntryTestApp {

  /** 受注番号のあとの文。番号と文の間に半角スペースを置く（PhoneOrderNoticeTest と同じ文）。 */
  private static final String PLACED_TEXT = " を受け付けました";

  private static final String DIFFERS = "先に送った内容で、受け付けています。直した内容は入っていません";
  private static final String UNREADABLE_TEXT = " は受け付けています。受注を読み込めないため、内容を示せません。入力し直さないでください";
  private static final Pattern FOCUS = Pattern.compile("data-focus-on-load");

  private final OffsetDateTime now = OffsetDateTime.now(ZoneId.of("Asia/Tokyo"));
  private EntryClient staff;
  private String bouquetId;

  @BeforeEach
  void logIn() {
    bouquetId = registerBouquet("S2 で電話を見る花束 " + UUID.randomUUID().toString().substring(0, 8), "5");
    staff = newClient();
    String name = "phone-desk-" + UUID.randomUUID().toString().substring(0, 8);
    staff.login(name, registerStaff(name));
  }

  @Test
  @DisplayName("電話の受注の行と内容の目印に「電話」の札を付け、WEB の受注は空（BR40.3、BR41.2）")
  void marksPhoneOrders() {
    String phone = place(OrderChannel.PHONE);
    String web = place(OrderChannel.WEB);

    String filter =
        "/staff/orders?deliveryDate=" + LocalDate.now(ZoneId.of("Asia/Tokyo")).plusDays(3);
    String phonePage = staff.get(filter + "&order=" + phone).body();
    assertThat(markOf(phonePage, phone)).isEqualTo("電話");
    assertThat(markOf(phonePage, web)).isEmpty();
    assertThat(phonePage)
        .containsPattern("<dt>目印</dt><dd><span class=\"channel-mark\"[^>]*>電話</span></dd>");
    String webPage = staff.get(filter + "&order=" + web).body();
    assertThat(webPage).contains("<dt>目印</dt><dd></dd>");
  }

  @Test
  @DisplayName("見出しのそばに「電話の注文を入力する」を置き、一覧を読めないときも置く（BR41.1）")
  void showsEntryButton() {
    assertThat(staff.get("/staff/orders").body())
        .containsPattern("<a [^>]*href=\"/staff/phone-orders/new\"[^>]*>電話の注文を入力する</a>");
    assertThat(whileOrderListBreaks(() -> staff.get("/staff/orders")).body())
        .containsPattern("<a [^>]*href=\"/staff/phone-orders/new\"[^>]*>電話の注文を入力する</a>");
  }

  @Test
  @DisplayName("placed のアドレスで開くと、知らせに操作の場所を移し、アドレスの値を除く印を付ける。resent と differs=yes は続きの文を足す（BR39.4）")
  void showsPlacedNotice() {
    String number = place(OrderChannel.PHONE);

    String placed = staff.get("/staff/orders?order=" + number + "&phoneOrder=placed").body();
    assertThat(placed)
        .containsPattern(
            "<[^>]*data-focus-on-load[^>]*data-drop-address-values=\"phoneOrder differs\"[^>]*>\\s*<p>電話の注文 "
                + number
                + PLACED_TEXT)
        .containsPattern("<main[^>]*data-answer-screen[^>]*data-adds-history")
        .doesNotContain(DIFFERS);
    assertThat(FOCUS.matcher(placed).results().count()).isEqualTo(1);
    assertThat(Pattern.compile("data-part-status").matcher(placed).results().count()).isEqualTo(1);

    String differs =
        staff.get("/staff/orders?order=" + number + "&phoneOrder=resent&differs=yes").body();
    assertThat(differs).contains("電話の注文 " + number + PLACED_TEXT, DIFFERS);
  }

  @Test
  @DisplayName("WEB の受注と、ない受注番号では、知らせを出さず、U5 の動きのまま（BR39.4）")
  void staysSilentForOtherOrders() {
    String web = place(OrderChannel.WEB);

    assertThat(staff.get("/staff/orders?order=" + web + "&phoneOrder=placed").body())
        .doesNotContain(PLACED_TEXT, "data-drop-address-values");
    HttpResponse<String> missing = staff.get("/staff/orders?order=A-9999&phoneOrder=placed");
    assertThat(missing.statusCode()).isEqualTo(404);
    assertThat(missing.body()).contains("この受注は見つかりません").doesNotContain(PLACED_TEXT);
  }

  @Test
  @DisplayName("一覧を読めないときは、見出しのすぐ下、故障の文の前に「受け付けています」を示す。番号の形が違えば示さない（BR39.4、Q14）")
  void explainsWhenListIsUnreadable() {
    String number = place(OrderChannel.PHONE);

    HttpResponse<String> failed =
        whileOrderListBreaks(
            () -> staff.get("/staff/orders?order=" + number + "&phoneOrder=placed"));

    assertThat(failed.statusCode()).isEqualTo(500);
    String page = failed.body();
    String notice = "電話の注文 " + number + UNREADABLE_TEXT;
    assertThat(page.indexOf(notice))
        .isPositive()
        .isGreaterThan(page.indexOf("<h1>受注一覧</h1>"))
        .isLessThan(page.indexOf("受注を読み込めませんでした。もう一度お試しください"));
    assertThat(page).containsPattern("data-focus-on-load[^>]*>\\s*<p>" + Pattern.quote(notice));
    assertThat(FOCUS.matcher(page).results().count()).isEqualTo(1);

    assertThat(
            whileOrderListBreaks(() -> staff.get("/staff/orders?order=B-1&phoneOrder=placed"))
                .body())
        .doesNotContain(UNREADABLE_TEXT);
    assertThat(staff.get("/staff/orders").body()).contains(number);
  }

  @Test
  @DisplayName("内容を読めないときは、一覧の知らせの場所に「受け付けています」、内容の場所に故障の文を示す（BR39.4、Q14）")
  void explainsWhenDetailIsUnreadable() {
    String number = place(OrderChannel.PHONE);

    HttpResponse<String> failed =
        whileOrderReadingBreaks(
            () -> staff.get("/staff/orders?order=" + number + "&phoneOrder=placed"));

    assertThat(failed.statusCode()).isEqualTo(500);
    String page = failed.body();
    assertThat(page)
        .contains("電話の注文 " + number + UNREADABLE_TEXT, "受注の内容を読み込めませんでした。もう一度お試しください")
        .doesNotContain(PLACED_TEXT);
    assertThat(page.indexOf(UNREADABLE_TEXT)).isLessThan(page.indexOf("受注の内容を読み込めませんでした"));
    assertThat(FOCUS.matcher(page).results().count()).isEqualTo(1);
    assertThat(
            whileOrderReadingBreaks(() -> staff.get("/staff/orders?order=A-1&phoneOrder=placed"))
                .body())
        .doesNotContain(UNREADABLE_TEXT);
  }

  @Test
  @DisplayName("範囲や絞り込みの入れ替えの答えには、知らせを出さない（BR39.4）")
  void leavesNoticeOutOfPartAnswers() {
    String number = place(OrderChannel.PHONE);

    String past = staff.get("/staff/orders?scope=past").body();
    String chosen = staff.get("/staff/orders?order=" + number).body();

    assertThat(past).doesNotContain(PLACED_TEXT, "data-drop-address-values");
    assertThat(chosen).doesNotContain(PLACED_TEXT, "data-drop-address-values");
    assertThat(Pattern.compile("data-part-status").matcher(chosen).results().count()).isEqualTo(1);
  }

  /** 決めた経路で、3 日後に届ける注文を受け付け、受注番号を返す。 */
  private String place(OrderChannel channel) {
    OrderInput input =
        new OrderInput(
            bouquetId,
            LocalDate.now(ZoneId.of("Asia/Tokyo")).plusDays(3).toString(),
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
            channel,
            now);
    assertThat(placed).isInstanceOf(PlacementResult.Placed.class);
    return ((PlacementResult.Placed) placed).orderNumber();
  }

  /** 一覧の行の目印の文字。行がなければ失敗にする。 */
  private static String markOf(String page, String number) {
    var row =
        Pattern.compile(
                Pattern.quote(number)
                    + "</a></th>(?:(?!</tr>).)*?<td data-testid=\"order-mark\">(?:<span[^>]*>)?([^<]*)",
                Pattern.DOTALL)
            .matcher(page);
    assertThat(row.find()).as("一覧に " + number + " の行がある").isTrue();
    return row.group(1);
  }
}
