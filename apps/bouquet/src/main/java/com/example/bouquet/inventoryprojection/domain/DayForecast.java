package com.example.bouquet.inventoryprojection.domain;

import java.time.LocalDate;
import java.util.OptionalLong;

/**
 * 1 日の本数。在庫が未入力なら、出庫予定のほかは空にする。0 では埋めない（BR15.6）。
 *
 * @param date 日付
 * @param demand 出庫予定
 * @param arrival 入荷予定
 * @param discard 廃棄予定
 * @param available 1 日の終わりの見込み。不足があれば 0
 * @param shortage 不足。前の日からの持ち越しを含む
 */
public record DayForecast(
    LocalDate date,
    long demand,
    OptionalLong arrival,
    OptionalLong discard,
    OptionalLong available,
    OptionalLong shortage) {

  static DayForecast demandOnly(LocalDate date, long demand) {
    OptionalLong unknown = OptionalLong.empty();
    return new DayForecast(date, demand, unknown, unknown, unknown, unknown);
  }
}
