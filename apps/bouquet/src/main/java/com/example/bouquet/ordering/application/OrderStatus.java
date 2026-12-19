package com.example.bouquet.ordering.application;

import java.util.Arrays;

/** 受注の状態（CT5）。 */
public enum OrderStatus {
  /** 受け付けた。 */
  ACCEPTED("accepted"),
  /** 取り消した。 */
  CANCELLED("cancelled");

  private final String code;

  OrderStatus(String code) {
    this.code = code;
  }

  /** 保存した文字から読む。知らない文字なら、例外にする。 */
  static OrderStatus of(String code) {
    return Arrays.stream(values())
        .filter(status -> status.code.equals(code))
        .findFirst()
        .orElseThrow();
  }
}
