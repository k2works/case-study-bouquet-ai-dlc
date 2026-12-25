package com.example.bouquet.ordering.application;

/** 受注の取り消しの答え（CT5 の cancelOrder、BR43.5）。どれも受注番号だけを持ち、内容は持たない。内容は、移った先の S2 が getOrder で読む。 */
public sealed interface CancelOutcome {

  /** 答えた受注番号。 */
  String orderNumber();

  /** 取り消した。 */
  record Cancelled(String orderNumber) implements CancelOutcome {}

  /** すでに取り消されていた。何も変えていない。 */
  record AlreadyCancelled(String orderNumber) implements CancelOutcome {}

  /** 出荷日の前日を過ぎていたので、取り消さなかった。 */
  record TooLate(String orderNumber) implements CancelOutcome {}

  /** その受注番号の受注がない。形の合わない番号も、これにする。 */
  record NotFound(String orderNumber) implements CancelOutcome {}
}
