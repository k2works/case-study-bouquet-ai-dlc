package com.bouquet.ordering.screen;

import java.time.LocalDate;

/**
 * 得意先が読む、自分の注文です（契約 C4）。注文したときに写した内容です。
 *
 * @param price 税込みの円
 * @param message お届けメッセージ。なければ null
 */
public record OwnOrder(
    OrderNumber orderNumber,
    String bouquetName,
    int price,
    LocalDate deliveryDate,
    Recipient recipient,
    String message) {

  @Override
  public String toString() {
    return "OwnOrder[***]";
  }
}
