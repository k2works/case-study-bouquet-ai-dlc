package com.example.bouquet.ordering.domain;

import java.time.OffsetDateTime;
import java.util.Optional;

/**
 * 保存先から読んだ受注 1 件と、その状態（PD25）。受注は個人情報を含むので、文字にしたときは受注番号だけを出す（BR9.1）。
 *
 * @param order 受注
 * @param status 受注の状態
 * @param cancelledAt 取り消した日時。受け付けた受注では空（LC27）
 */
public record FoundOrder(Order order, String status, Optional<OffsetDateTime> cancelledAt) {

  @Override
  public String toString() {
    return "FoundOrder[" + order.number().text() + "]";
  }
}
