package com.example.bouquet.ordering.application;

import com.example.bouquet.ordering.domain.OrderNumber;

/** 受注番号の形を、ほかの部品に答える（SD46、LC24）。形の決まりは {@link OrderNumber} の 1 か所に置く。 */
public final class OrderNumbers {

  private OrderNumbers() {}

  /** 文字が受注番号の形か。保存先は読まない。 */
  public static boolean isWellFormed(String text) {
    return OrderNumber.parse(text).isPresent();
  }
}
