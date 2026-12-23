package com.bouquet.ordering.internal;

import com.bouquet.ordering.screen.OrderStatus;
import java.time.LocalDate;

/**
 * 受注一覧の絞り込みです。null の項目は条件に入れません（BR19.2）。
 *
 * @param deliveryDate 届け日
 * @param shippingDate 出荷日
 * @param status 状態
 */
record OrderCondition(LocalDate deliveryDate, LocalDate shippingDate, OrderStatus status) {

  static final OrderCondition NONE = new OrderCondition(null, null, null);
}
