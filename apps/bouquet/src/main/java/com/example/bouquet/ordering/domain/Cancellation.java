package com.example.bouquet.ordering.domain;

import java.time.LocalDate;

/** 受注を取り消せるか（BR43.1、RD73）。時計を読まず、渡した今日の日付で決める。 */
public enum Cancellation {
  /** 取り消せる。 */
  POSSIBLE,
  /** 出荷日の前日を過ぎたので、取り消せない。 */
  TOO_LATE,
  /** すでに取り消してある。 */
  ALREADY_CANCELLED;

  /**
   * 受注の状態と出荷日と今日から決める。
   *
   * @param status 保存した受注の状態
   * @param shippingDate 出荷日
   * @param today 日本時間の今日
   */
  public static Cancellation of(String status, LocalDate shippingDate, LocalDate today) {
    return switch (status) {
      case "accepted" -> today.isBefore(shippingDate) ? POSSIBLE : TOO_LATE;
      case "cancelled" -> ALREADY_CANCELLED;
      default -> throw new IllegalStateException("知らない受注の状態です");
    };
  }
}
