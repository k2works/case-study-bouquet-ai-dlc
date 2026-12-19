package com.example.bouquet.staffui;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** スタッフ用の画面に示す、日付と日時の書き方。 */
final class DateTexts {

  private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("M/d");
  private static final DateTimeFormatter DATE_WITH_DAY =
      DateTimeFormatter.ofPattern("M/d（E）", Locale.JAPANESE);
  private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("M/d HH:mm");

  private DateTexts() {}

  /** 「12/19」の形。 */
  static String date(LocalDate date) {
    return DATE.format(date);
  }

  /** 「12/19（土）」の形。 */
  static String dateWithDay(LocalDate date) {
    return DATE_WITH_DAY.format(date);
  }

  /** 「12/19 08:50」の形。 */
  static String time(OffsetDateTime time) {
    return TIME.format(time);
  }
}
