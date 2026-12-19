package com.example.bouquet.ordering.domain;

import java.time.LocalDate;

/**
 * 選べる届け日の範囲。両端を含む（BR3.2）。
 *
 * @param first いちばん早い日
 * @param last いちばん遅い日
 */
public record DeliveryPeriod(LocalDate first, LocalDate last) {

  private static final int FIRST_DAYS_AHEAD = 3;
  private static final int LAST_DAYS_AHEAD = 30;

  /** 注文日から決まる範囲。 */
  public static DeliveryPeriod orderedOn(LocalDate orderDate) {
    return new DeliveryPeriod(
        orderDate.plusDays(FIRST_DAYS_AHEAD), orderDate.plusDays(LAST_DAYS_AHEAD));
  }

  /** 範囲の中の日か。 */
  public boolean contains(LocalDate date) {
    return !date.isBefore(first) && !date.isAfter(last);
  }
}
