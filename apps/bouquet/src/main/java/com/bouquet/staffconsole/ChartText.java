package com.bouquet.staffconsole;

import java.time.LocalDate;

/** グラフと代わりの文章に使う、数値と日付の書き方です。表の「在庫予定数」と同じ記号（U+2212）を使います。 */
final class ChartText {

  private static final String MINUS = "\u2212";

  private ChartText() {}

  /** 整数の文字です。マイナスには「−」（U+2212）が付きます。 */
  static String signed(int value) {
    return value < 0 ? MINUS + -(long) value : String.valueOf(value);
  }

  /** 「12/25」の形の日付です。 */
  static String date(LocalDate date) {
    return date.getMonthValue() + "/" + date.getDayOfMonth();
  }
}
