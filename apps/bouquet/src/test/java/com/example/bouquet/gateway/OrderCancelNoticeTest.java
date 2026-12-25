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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** 取り消したあとに移った先の S2 の知らせ（BR45.5、RD66、RD75、SD51、NFR3.33、AC7.1.2）。 */
@Tag("u9")
@DisplayName("取り消したあとの S2 の知らせ")
class OrderCancelNoticeTest extends EntryTestApp {

  private static final ZoneId TOKYO = ZoneId.of("Asia/Tokyo");
  private static final Pattern FOCUS = Pattern.compile("data-focus-on-load");
  private static final Pattern PART_STATUS = Pattern.compile("data-part-status");

  /** 受け取る側の時計の時刻。過去にして、今日以降の受注を残さない（Q18）。 */
  private final OffsetDateTime now = OffsetDateTime.parse("2005-03-10T10:00:00+09:00");

  private final LocalDate shipping = now.toLocalDate().plusDays(4);
  private EntryClient staff;
  private String bouquetId;
  private String list;

  @AfterEach
  void release() {
    releaseClock();
  }

  @BeforeEach
  void logIn() {
    fixClock(now);
    bouquetId = registerBouquet("知らせを見る花束 " + UUID.randomUUID().toString().substring(0, 8), "5");
    staff = newClient();
    String name = "cancel-notice-" + UUID.randomUUID().toString().substring(0, 8);
    staff.login(name, registerStaff(name));
    list = "/staff/orders?shippingDate=" + shipping;
  }

  @Test
  @DisplayName("done、already、tooLate の知らせを、決まった色と役割で示し、操作の場所とアドレスの値を除く印を付ける")
  void showsNotices() {
    String done = cancel(placeOrder(bouquetId, shipping, now));
    String already = placeOrder(bouquetId, shipping, now);
    ordering.cancelOrder(already, now);
    String alreadyAddress = cancel(already);
    String tooLate = cancel(placeOrder(bouquetId, now.toLocalDate(), now.minusDays(3)));

    assertNotice(
        staff.get(done).body(),
        "success",
        "status",
        "受注 " + numberIn(done) + " を取り消しました。在庫推移の出庫予定からも除きました");
    assertNotice(
        staff.get(alreadyAddress).body(), "info", "status", "受注 " + already + " は、すでに取り消されています");
    assertNotice(
        staff.get(tooLate).body(),
        "error",
        "alert",
        "出荷日の前日を過ぎたため、受注 " + numberIn(tooLate) + " を取り消せませんでした");
  }

  @Test
  @DisplayName("受け付けた受注のアドレスに cancel=done を付けても、知らせは出ない")
  void ignoresMismatchedValue() {
    String number = placeOrder(bouquetId, shipping, now);

    String page = staff.get(list + "&order=" + number + "&cancel=done").body();

    assertThat(page).doesNotContain("data-testid=\"cancel-notice\"");
    assertThat(FOCUS.matcher(page).find()).isFalse();
  }

  @Test
  @DisplayName("移った先の S2 で一覧か内容を読めないときは、値に合わせて、済んでいるか、取り消していないかを示す")
  void showsUnreadableNotices() {
    String done = cancel(placeOrder(bouquetId, shipping, now));
    String already = placeOrder(bouquetId, shipping, now);
    ordering.cancelOrder(already, now);
    String alreadyAddress = cancel(already);
    String tooLateNumber = placeOrder(bouquetId, now.toLocalDate(), now.minusDays(3));
    String tooLate = cancel(tooLateNumber);
    String settled = " の取り消しは済んでいます。受注を読み込めないため、内容を示せません。もう一度取り消す必要はありません";
    String kept = " は取り消していません。出荷日の前日を過ぎていました。受注を読み込めないため、内容を示せません";

    for (String address : new String[] {done, alreadyAddress}) {
      String listBroken = whileOrderListBreaks(() -> staff.get(address)).body();
      String detailBroken = whileOrderReadingBreaks(() -> staff.get(address)).body();
      assertNotice(listBroken, "error", "alert", "受注 " + numberIn(address) + settled);
      assertNotice(detailBroken, "error", "alert", "受注 " + numberIn(address) + settled);
      assertThat(listBroken.indexOf("data-testid=\"cancel-notice\""))
          .isGreaterThan(listBroken.indexOf("<h1>受注一覧</h1>"))
          .isLessThan(listBroken.indexOf("data-testid=\"orders-failed\""));
    }
    assertNotice(
        whileOrderListBreaks(() -> staff.get(tooLate)).body(),
        "error",
        "alert",
        "受注 " + tooLateNumber + kept);
    assertNotice(
        whileOrderReadingBreaks(() -> staff.get(tooLate)).body(),
        "error",
        "alert",
        "受注 " + tooLateNumber + kept);
    assertThat(statusOf(tooLateNumber)).isEqualTo("accepted");
    assertThat(statusOf(numberIn(done))).isEqualTo("cancelled");
    assertThat(statusOf(already)).isEqualTo("cancelled");
  }

  @Test
  @DisplayName("cancel=notFound で内容が見つからないときは、見つからない文に操作の場所とアドレスの値を除く印を付ける。見つかる受注では何も出ない（RD75）")
  void pointsToMissingOrder() {
    String missing = cancel("A-9999");
    String found = placeOrder(bouquetId, shipping, now);

    HttpResponse<String> answer = staff.get(missing);
    String foundPage = staff.get(list + "&order=" + found + "&cancel=notFound").body();

    assertThat(answer.statusCode()).isEqualTo(404);
    assertThat(answer.body())
        .containsPattern(
            "<p [^>]*data-focus-on-load=\"true\"[^>]*data-drop-address-values=\"cancel\"[^>]*data-testid=\"order-not-found\"")
        .doesNotContain("data-testid=\"cancel-notice\"");
    assertThat(FOCUS.matcher(answer.body()).results().count()).isEqualTo(1);
    assertThat(foundPage).doesNotContain("data-testid=\"cancel-notice\"");
    assertThat(FOCUS.matcher(foundPage).find()).isFalse();
  }

  @Test
  @DisplayName("電話の知らせと取り消しの知らせを両方示すときは、電話の知らせの下に置き、操作の場所は取り消しの知らせに移す（RD75）")
  void placesBelowPhoneNotice() {
    String number = placePhone();
    ordering.cancelOrder(number, now);

    String page = staff.get(list + "&order=" + number + "&phoneOrder=placed&cancel=already").body();

    assertThat(page.indexOf("data-testid=\"phone-order-notice\""))
        .isGreaterThan(-1)
        .isLessThan(page.indexOf("data-testid=\"cancel-notice\""));
    assertThat(FOCUS.matcher(page).results().count()).isEqualTo(1);
    assertThat(page)
        .containsPattern("data-focus-on-load=\"true\"[^>]*data-testid=\"cancel-notice\"");
  }

  @Test
  @DisplayName("範囲、絞り込み、ページの入れ替えの答えには、取り消しの知らせがない")
  void leavesNoticeOutOfPartAnswers() {
    String number = placeOrder(bouquetId, shipping, now);
    ordering.cancelOrder(number, now);

    for (String address :
        new String[] {"/staff/orders?scope=past", list, list + "&order=" + number}) {
      assertThat(staff.get(address).body())
          .as(address)
          .doesNotContain("data-testid=\"cancel-notice\"")
          .doesNotContain("data-drop-address-values=\"cancel\"");
    }
  }

  /** 取り消しの POST を送り、移った先のアドレスを返す。 */
  private String cancel(String number) {
    HttpResponse<String> answer =
        staff.submit(
            list,
            OrderCancelTest.CANCEL,
            "order",
            number,
            "scope",
            "upcoming",
            "deliveryDate",
            "",
            "shippingDate",
            shipping.toString(),
            "page",
            "1");
    assertThat(answer.statusCode()).isEqualTo(303);
    String location = location(answer);
    return location.substring(location.indexOf("/staff/orders"));
  }

  private static void assertNotice(String page, String tone, String role, String text) {
    assertThat(page)
        .contains(
            "<div class=\"notice "
                + tone
                + "\" tabindex=\"-1\" data-focus-on-load=\"true\" data-drop-address-values=\"cancel\" role=\""
                + role
                + "\" data-testid=\"cancel-notice\"><p>"
                + text
                + "</p></div>");
    assertThat(FOCUS.matcher(page).results().count()).isEqualTo(1);
    assertThat(PART_STATUS.matcher(page).results().count()).isLessThanOrEqualTo(1);
  }

  private static String numberIn(String address) {
    var found = Pattern.compile("order=(A-[0-9]+)").matcher(address);
    assertThat(found.find()).isTrue();
    return found.group(1);
  }

  private String placePhone() {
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

  private String statusOf(String number) {
    return database
        .sql("SELECT status FROM orders WHERE order_number = :number")
        .param("number", number)
        .query(String.class)
        .single();
  }
}
