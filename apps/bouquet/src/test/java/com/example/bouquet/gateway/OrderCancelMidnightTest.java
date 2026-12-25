package com.example.bouquet.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * 取り消しの 0 時の区切り（BR43.1、BR43.3、RD73、NFR14.13、AC7.1.3）。今日は受け取る側の時計の日本時間の日付で、操作ごとに決まる。時計は {@link
 * EntryTestApp#at} で操作ごとに決める（U8 の PhoneOrderMidnightTest と同じ形。Q16）。
 */
@Tag("u9")
@DisplayName("取り消しの 0 時の区切り")
class OrderCancelMidnightTest extends EntryTestApp {

  private static final ZoneId JAPAN = ZoneId.of("Asia/Tokyo");
  private static final String TOO_LATE = "出荷日の前日を過ぎたため、取り消せません";

  @Test
  @DisplayName("出荷日の前日の 23:59:59 なら取り消せ、0:00:00 からは取り消せない。窓を開いたあとに 0 時を過ぎても取り消さない")
  void crossesMidnight() {
    // 過去の日にして、今日以降の受注を残さない（Q18）
    crossMidnight(LocalDate.of(2005, 8, 20));
  }

  @Test
  @DisplayName("12/31 から 1/1 をまたいでも、同じく区切る")
  void crossesYearEnd() {
    crossMidnight(LocalDate.of(2005, 12, 31));
  }

  /** day の 23:59:59 と、翌日の 0:00:00 に操作する。出荷日は day の翌日。 */
  private void crossMidnight(LocalDate day) {
    OffsetDateTime before = time(day, 23, 59, 59);
    OffsetDateTime after = time(day.plusDays(1), 0, 0, 0);
    LocalDate shipping = day.plusDays(1);
    String bouquetId =
        registerBouquet("0 時の取り消しの花束 " + UUID.randomUUID().toString().substring(0, 8), "3");
    OffsetDateTime placedAt = before.minusDays(4);
    String cancelledBefore = placeOrder(bouquetId, shipping, placedAt);
    String refusedAfter = placeOrder(bouquetId, shipping, placedAt);
    String openedBefore = placeOrder(bouquetId, shipping, placedAt);
    String loginName = "cancel-midnight-" + UUID.randomUUID().toString().substring(0, 8);
    String password = registerStaff(loginName);
    EntryClient staff = newClient();
    String list = "/staff/orders?shippingDate=" + shipping;

    HttpResponse<String> done =
        at(
            before,
            () -> {
              staff.login(loginName, password);
              return staff.submit(list, OrderCancelTest.CANCEL, fields(cancelledBefore, shipping));
            });
    HttpResponse<String> dialog =
        at(
            before,
            () -> staff.submit(list, OrderCancelCheckTest.CHECK, fields(openedBefore, shipping)));
    String detail = at(after, () -> staff.get(list + "&order=" + refusedAfter).body());
    HttpResponse<String> refused =
        at(after, () -> staff.submit(list, OrderCancelTest.CANCEL, fields(refusedAfter, shipping)));
    HttpResponse<String> late =
        at(after, () -> staff.submit(list, OrderCancelTest.CANCEL, fields(openedBefore, shipping)));

    assertThat(location(done)).endsWith("&order=" + cancelledBefore + "&cancel=done");
    assertThat(statusOf(cancelledBefore)).isEqualTo("cancelled");
    assertThat(dialog.body()).contains("data-testid=\"cancel-dialog\"");
    assertThat(detail).contains(TOO_LATE).doesNotContain("data-testid=\"order-cancel\"");
    assertThat(location(refused)).endsWith("&order=" + refusedAfter + "&cancel=tooLate");
    assertThat(location(late)).endsWith("&order=" + openedBefore + "&cancel=tooLate");
    assertThat(statusOf(refusedAfter)).isEqualTo("accepted");
    assertThat(statusOf(openedBefore)).isEqualTo("accepted");
  }

  private static String[] fields(String number, LocalDate shipping) {
    return new String[] {
      "order",
      number,
      "scope",
      "upcoming",
      "deliveryDate",
      "",
      "shippingDate",
      shipping.toString(),
      "page",
      "1"
    };
  }

  private static OffsetDateTime time(LocalDate day, int hour, int minute, int second) {
    return day.atTime(hour, minute, second).atZone(JAPAN).toOffsetDateTime();
  }

  private String statusOf(String number) {
    return database
        .sql("SELECT status FROM orders WHERE order_number = :number")
        .param("number", number)
        .query(String.class)
        .single();
  }
}
