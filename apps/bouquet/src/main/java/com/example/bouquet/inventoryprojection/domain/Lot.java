package com.example.bouquet.inventoryprojection.domain;

import java.time.LocalDate;

/**
 * 入荷分。同じ日に入荷した花材の本数。
 *
 * @param arrivedOn 入荷日。入荷予定では、入荷する日
 * @param quantity 本数
 */
public record Lot(LocalDate arrivedOn, long quantity) {

  /** 使える最後の日（BR14.3）。 */
  LocalDate lastUsableDate(int shelfLifeDays) {
    return arrivedOn.plusDays(shelfLifeDays);
  }
}
