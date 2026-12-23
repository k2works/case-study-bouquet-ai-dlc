package com.bouquet.ordering.screen;

import java.time.LocalDate;

/**
 * 受注一覧の 1 行です（BR19.1）。
 *
 * @param channel 受付方法の名前。WEB または 電話
 * @param ordererName 注文したときに写した、注文した人の氏名
 */
public record OrderListRow(
    OrderNumber orderNumber,
    String channel,
    String ordererName,
    String bouquetName,
    String recipientName,
    LocalDate shippingDate,
    LocalDate deliveryDate,
    OrderStatus status) {

  @Override
  public String toString() {
    return "OrderListRow[***]";
  }
}
