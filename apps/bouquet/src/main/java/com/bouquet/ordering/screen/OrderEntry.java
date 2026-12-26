package com.bouquet.ordering.screen;

/** 注文の入力です。入れられた文字のまま受け取ります。ログに出ないように、文字にしても中身を見せません（BR1.4）。 */
public record OrderEntry(
    String bouquetId,
    String deliveryDate,
    String recipientName,
    String recipientAddress,
    String recipientPhone,
    String message) {

  @Override
  public String toString() {
    return "OrderEntry[***]";
  }
}
