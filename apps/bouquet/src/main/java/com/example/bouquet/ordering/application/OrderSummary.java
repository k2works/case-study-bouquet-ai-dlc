package com.example.bouquet.ordering.application;

import com.example.bouquet.ordering.domain.FoundOrder;
import com.example.bouquet.ordering.domain.ListedOrder;
import com.example.bouquet.ordering.domain.Order;
import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * 一覧に示す受注（CT5）。届け先の名前を含むので、文字にしたときは受注番号だけを出す（BR9.1）。
 *
 * @param orderNumber 受注番号
 * @param orderedAt 受け付けた日時
 * @param bouquetName 注文時の花束名
 * @param shippingDate 出荷日
 * @param deliveryDate 届け日
 * @param recipientName 届け先の名前
 * @param channel 受け付けた道筋
 * @param status 受注の状態
 */
public record OrderSummary(
    String orderNumber,
    OffsetDateTime orderedAt,
    String bouquetName,
    LocalDate shippingDate,
    LocalDate deliveryDate,
    String recipientName,
    OrderChannel channel,
    OrderStatus status) {

  static OrderSummary of(FoundOrder found) {
    Order order = found.order();
    return new OrderSummary(
        order.number().text(),
        order.orderedAt(),
        order.bouquet().name(),
        order.shippingDate(),
        order.deliveryDate(),
        order.recipient().name(),
        OrderChannel.of(order.channel()),
        OrderStatus.of(found.status()));
  }

  static OrderSummary of(ListedOrder order) {
    return new OrderSummary(
        order.number().text(),
        order.orderedAt(),
        order.bouquetName(),
        order.shippingDate(),
        order.deliveryDate(),
        order.recipientName(),
        OrderChannel.of(order.channel()),
        OrderStatus.of(order.status()));
  }

  @Override
  public String toString() {
    return "OrderSummary[" + orderNumber + "]";
  }
}
