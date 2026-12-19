package com.example.bouquet.ordering.domain;

import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * 一覧に載せる受注。一覧に要る項目だけを読む。届け先の名前を含むので、文字にしたときは受注番号だけを出す（BR9.1）。
 *
 * @param number 受注番号
 * @param orderedAt 受け付けた日時
 * @param bouquetName 注文時の花束名
 * @param shippingDate 出荷日
 * @param deliveryDate 届け日
 * @param recipientName 届け先の名前
 * @param channel 受け付けた道筋
 * @param status 受注の状態
 */
public record ListedOrder(
    OrderNumber number,
    OffsetDateTime orderedAt,
    String bouquetName,
    LocalDate shippingDate,
    LocalDate deliveryDate,
    String recipientName,
    String channel,
    String status) {

  @Override
  public String toString() {
    return "ListedOrder[" + number.text() + "]";
  }
}
