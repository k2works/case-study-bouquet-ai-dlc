package com.example.bouquet.ordering.application;

import com.example.bouquet.ordering.domain.Cancellation;

/** 受注の内容に添える、取り消せるか（CT5 の OrderDetail、BR45.1、Q3）。StaffUI は domain を見ないので、application に写しを置く。 */
public enum OrderCancellation {
  /** 取り消せる。 */
  POSSIBLE,
  /** 出荷日の前日を過ぎたので、取り消せない。 */
  TOO_LATE,
  /** すでに取り消してある。 */
  ALREADY_CANCELLED;

  static OrderCancellation of(Cancellation cancellation) {
    return switch (cancellation) {
      case POSSIBLE -> POSSIBLE;
      case TOO_LATE -> TOO_LATE;
      case ALREADY_CANCELLED -> ALREADY_CANCELLED;
    };
  }
}
