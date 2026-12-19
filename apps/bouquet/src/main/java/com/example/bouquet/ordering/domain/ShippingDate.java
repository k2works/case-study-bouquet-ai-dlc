package com.example.bouquet.ordering.domain;

import java.time.LocalDate;

/** 出荷日の決まり。 */
public final class ShippingDate {

  private ShippingDate() {}

  /** 届け日の前日（BR3.3）。 */
  public static LocalDate of(LocalDate deliveryDate) {
    return deliveryDate.minusDays(1);
  }
}
