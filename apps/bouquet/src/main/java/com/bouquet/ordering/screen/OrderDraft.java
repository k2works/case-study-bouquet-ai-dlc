package com.bouquet.ordering.screen;

import java.time.LocalDate;

/**
 * 確かめ終えた注文の入力です。確認の画面に出します。
 *
 * @param message お届けメッセージ。なければ null
 */
public record OrderDraft(
    long bouquetId, LocalDate deliveryDate, Recipient recipient, String message) {

  @Override
  public String toString() {
    return "OrderDraft[***]";
  }
}
