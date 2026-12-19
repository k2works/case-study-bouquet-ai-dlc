package com.example.bouquet.ordering.domain;

import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * 受注。確定した 1 回の注文。個人情報を含むので、文字にしたときは受注番号だけを出す（BR9.1）。
 *
 * @param number 受注番号
 * @param submissionKey 1 回の注文を見分ける値
 * @param channel 受け付けた道筋
 * @param orderedAt 受け付けた日時
 * @param deliveryDate 届け日
 * @param bouquet 注文時の花束の写し
 * @param recipient 届け先
 * @param message お届けメッセージ。なければ空の文字
 * @param customer 注文者
 */
public record Order(
    OrderNumber number,
    String submissionKey,
    String channel,
    OffsetDateTime orderedAt,
    LocalDate deliveryDate,
    OfferedBouquet bouquet,
    Recipient recipient,
    String message,
    Customer customer) {

  /** 出荷日（BR3.3）。 */
  public LocalDate shippingDate() {
    return ShippingDate.of(deliveryDate);
  }

  @Override
  public String toString() {
    return "Order[" + number.text() + "]";
  }
}
