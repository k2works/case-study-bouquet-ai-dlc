package com.example.bouquet.inventoryprojection.domain;

import java.time.LocalDate;
import java.util.stream.Stream;

/**
 * 在庫推移を示す期間。今日を 1 日目とする（BR16.4）。
 *
 * @param today 今日の日付。日本時間
 * @param days 示す日数
 */
public record Period(LocalDate today, int days) {

  /** 示す最後の日。 */
  public LocalDate lastDate() {
    return today.plusDays(days - 1L);
  }

  /** 示す日。日を飛ばさない。 */
  Stream<LocalDate> dates() {
    return today.datesUntil(today.plusDays(days));
  }

  boolean contains(LocalDate date) {
    return !date.isBefore(today) && !date.isAfter(lastDate());
  }
}
