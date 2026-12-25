package com.example.bouquet.gateway;

import static com.example.bouquet.gateway.EntryClient.hiddenFields;
import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * S7 の 0 時の区切り（RD63、BR38.4、BR39.5、NFR14.12、Q12、Q21）。届け日の範囲は、受け取る側の時計で、操作ごとに決まる。時計は {@link
 * EntryTestApp#at} で操作ごとに決め、ログイン、確認、受け付けを、0 時の前とあとの決まった時刻に送る。
 */
@Tag("u8")
@DisplayName("S7 の 0 時の区切り")
class PhoneOrderMidnightTest extends EntryTestApp {

  private static final ZoneId JAPAN = ZoneId.of("Asia/Tokyo");
  private static final String NEW = "/staff/phone-orders/new";
  private static final Pattern DATE_OPTION =
      Pattern.compile("<option value=\"(\\d{4}-\\d\\d-\\d\\d)\"");

  @Test
  @DisplayName("23:59:59 に確認し、0:00:00 に受け付けると、届け日を選び直してもらい、選び直す画面には新しい範囲の日だけが並ぶ")
  void asksForAnotherDateAfterMidnight() {
    crossMidnight(LocalDate.now(JAPAN).plusDays(1));
  }

  @Test
  @DisplayName("12/31 から 1/1 をまたいでも、同じく届け日を選び直してもらう")
  void asksForAnotherDateAfterYearEnd() {
    crossMidnight(LocalDate.of(LocalDate.now(JAPAN).getYear(), 12, 31));
  }

  /** day の 23:59:59 に S7 を開いて確認し、翌日の 0:00:00 に受け付ける。 */
  private void crossMidnight(LocalDate day) {
    OffsetDateTime before = time(day, 23, 59, 59);
    OffsetDateTime after = time(day.plusDays(1), 0, 0, 0);
    String bouquetId =
        registerBouquet("0 時をまたぐ花束 " + UUID.randomUUID().toString().substring(0, 8), "3");
    String loginName = "phone-midnight-" + UUID.randomUUID().toString().substring(0, 8);
    String password = registerStaff(loginName);
    EntryClient staff = newClient();
    String earliest = day.plusDays(3).toString();

    HttpResponse<String> confirmation =
        at(
            before,
            () -> {
              staff.login(loginName, password);
              Map<String, String> sent = new LinkedHashMap<>(hiddenFields(staff.get(NEW).body()));
              sent.put("bouquetId", bouquetId);
              sent.put("deliveryDate", earliest);
              sent.put("recipientName", "見本 夜中");
              sent.put("recipientAddress", "架空県見本市 7-8-9");
              sent.put("recipientPhone", "000-0000-0004");
              sent.put("message", "");
              sent.put("customerName", "見本 受付");
              sent.put("customerPhone", "000-0000-0005");
              sent.put("customerEmail", "");
              sent.put("_csrf", staff.csrf(NEW));
              return staff.post("/staff/phone-orders/check", sent);
            });
    assertThat(confirmation.body()).contains("action=\"/staff/phone-orders/place\"");

    HttpResponse<String> refused =
        at(after, () -> staff.post("/staff/phone-orders/place", withToken(staff, confirmation)));

    assertThat(refused.statusCode()).isEqualTo(409);
    assertThat(refused.body())
        .contains("受け付けは完了していません", "届け日を選び直してください", "届け日を選び直す")
        .doesNotContain("この内容で受け付ける");

    String entry =
        at(
            after,
            () -> {
              Map<String, String> back = withToken(staff, refused);
              back.put("purpose", "chooseDeliveryDate");
              return staff.post("/staff/phone-orders/edit", back).body();
            });
    List<String> dates = DATE_OPTION.matcher(entry).results().map(found -> found.group(1)).toList();
    assertThat(dates)
        .hasSize(28)
        .startsWith(day.plusDays(4).toString())
        .endsWith(day.plusDays(31).toString())
        .doesNotContain(earliest);
    assertThat(entry).contains("value=\"見本 夜中\"");
  }

  private static Map<String, String> withToken(EntryClient staff, HttpResponse<String> answer) {
    Map<String, String> fields = new LinkedHashMap<>(hiddenFields(answer.body()));
    fields.put("_csrf", staff.csrf(NEW));
    return fields;
  }

  private static OffsetDateTime time(LocalDate day, int hour, int minute, int second) {
    return day.atTime(hour, minute, second).atZone(JAPAN).toOffsetDateTime();
  }
}
