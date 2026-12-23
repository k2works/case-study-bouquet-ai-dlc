package com.bouquet.ordering.screen;

import java.time.LocalDate;

/**
 * 得意先が読む、自分の注文です（契約 C4）。注文したときに写した内容です。
 *
 * <p>取り消したスタッフの名前と時刻は持ちません（BR23.1）。
 *
 * @param price 税込みの円
 * @param message お届けメッセージ。なければ null
 * @param status 状態
 * @param cancelledOn 取り消した日。取消のときだけ。そうでなければ null
 */
public record OwnOrder(
    OrderNumber orderNumber,
    String bouquetName,
    int price,
    LocalDate deliveryDate,
    Recipient recipient,
    String message,
    OrderStatus status,
    LocalDate cancelledOn) {

  @Override
  public String toString() {
    return "OwnOrder[***]";
  }
}
