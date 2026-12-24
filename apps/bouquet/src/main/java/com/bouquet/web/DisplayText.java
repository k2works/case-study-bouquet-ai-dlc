package com.bouquet.web;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.springframework.stereotype.Component;

/** 日付と金額の見せ方です（interaction-spec.md の「表示の形」）。画面のひな形からも使います。 */
@Component("displayText")
public class DisplayText {

  private static final DateTimeFormatter CUSTOMER_DATE =
      DateTimeFormatter.ofPattern("u 年 M 月 d 日（E）", Locale.JAPAN);
  private static final DateTimeFormatter STAFF_DATE =
      DateTimeFormatter.ofPattern("u/MM/dd（E）", Locale.JAPAN);
  private static final DateTimeFormatter TABLE_DATE =
      DateTimeFormatter.ofPattern("M/d（E）", Locale.JAPAN);
  private static final DateTimeFormatter STAFF_DATE_TIME =
      DateTimeFormatter.ofPattern("u/MM/dd HH:mm", Locale.JAPAN);
  private static final ZoneId JAPAN = ZoneId.of("Asia/Tokyo");

  /** 得意先向けの日付。例：2026 年 12 月 25 日（金）。 */
  public String customerDate(LocalDate date) {
    return CUSTOMER_DATE.format(date);
  }

  /** スタッフ向けの日付。例：2026/12/25（金）。 */
  public String staffDate(LocalDate date) {
    return STAFF_DATE.format(date);
  }

  /** 在庫推移の表の日付。例：12/25（金）。 */
  public String tableDate(LocalDate date) {
    return TABLE_DATE.format(date);
  }

  /** スタッフ向けの日時。日本時間で示します。例：2026/12/21 10:00。 */
  public String staffDateTime(OffsetDateTime moment) {
    return STAFF_DATE_TIME.format(moment.atZoneSameInstant(JAPAN));
  }

  /** 税込みの金額。例：5,000 円（税込み）。 */
  public String price(int yen) {
    return amount(yen) + "（税込み）";
  }

  /** 見出しに税込みと書いた表の金額。例：5,000 円。 */
  public String amount(int yen) {
    return "%,d 円".formatted(yen);
  }
}
