package com.example.bouquet.storefrontui;

import com.example.bouquet.ordering.application.DeliveryRange;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;

/** 届け日の、画面での書き方。 */
final class DeliveryDates {

  private static final DateTimeFormatter WITH_DAY_OF_WEEK =
      DateTimeFormatter.ofPattern("uuuu/MM/dd（E）", Locale.JAPANESE);
  private static final DateTimeFormatter SHORT = DateTimeFormatter.ofPattern("M/d");

  private DeliveryDates() {}

  /** 選べる日を、早い順に並べる。 */
  static List<Choice> choices(DeliveryRange range) {
    return range
        .firstDate()
        .datesUntil(range.lastDate().plusDays(1))
        .map(date -> new Choice(date.toString(), label(date)))
        .toList();
  }

  /** 届いた文字の日が、選べる範囲の中か。読めない日は、範囲の外とする。 */
  static boolean isChoosable(DeliveryRange range, String text) {
    try {
      LocalDate date = LocalDate.parse(text);
      return !date.isBefore(range.firstDate()) && !date.isAfter(range.lastDate());
    } catch (DateTimeParseException unreadable) {
      return false;
    }
  }

  /** 「12/22 から 1/18 までの日」。 */
  static String period(DeliveryRange range) {
    return SHORT.format(range.firstDate()) + " から " + SHORT.format(range.lastDate()) + " までの日";
  }

  /** 「2026/12/22（火）」。 */
  static String label(LocalDate date) {
    return WITH_DAY_OF_WEEK.format(date);
  }

  /** 届いた文字の日を、曜日付きで書く。読めなければ空。 */
  static String label(String text) {
    try {
      return label(LocalDate.parse(text.strip()));
    } catch (DateTimeParseException unreadable) {
      return "";
    }
  }

  /**
   * 選べる日。
   *
   * @param value 送る値
   * @param label 示す文字
   */
  record Choice(String value, String label) {}
}
