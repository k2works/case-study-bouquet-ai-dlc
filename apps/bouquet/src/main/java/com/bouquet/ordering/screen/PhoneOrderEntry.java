package com.bouquet.ordering.screen;

/**
 * 電話注文の入力です（BR38.2）。入れられた文字のまま受け取ります。ログに出ないように、文字にしても中身を見せません（BR1.4）。
 *
 * @param ordererName 注文した人の氏名
 * @param ordererPhone 注文した人の電話番号
 * @param order 届け先、メッセージ、花束、届け日。WEB の注文と同じ入力
 */
public record PhoneOrderEntry(String ordererName, String ordererPhone, OrderEntry order) {

  @Override
  public String toString() {
    return "PhoneOrderEntry[***]";
  }
}
