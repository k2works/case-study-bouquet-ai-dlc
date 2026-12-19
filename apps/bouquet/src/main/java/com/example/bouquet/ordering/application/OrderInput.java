package com.example.bouquet.ordering.application;

/**
 * 注文の入力（CT4）。届いた文字のまま渡す。個人情報を含むので、文字にしても中身を出さない（BR9.1）。
 *
 * @param bouquetId 選んだ花束の番号
 * @param deliveryDate 届け日。2026-12-22 の形
 * @param recipient 届け先
 * @param message お届けメッセージ。なくてもよい
 * @param customer 注文者
 */
public record OrderInput(
    String bouquetId,
    String deliveryDate,
    RecipientInput recipient,
    String message,
    CustomerInput customer) {

  /**
   * 届け先の入力。
   *
   * @param name お名前
   * @param address 住所
   * @param phone 電話番号
   */
  public record RecipientInput(String name, String address, String phone) {

    @Override
    public String toString() {
      return "RecipientInput[***]";
    }
  }

  /**
   * 注文者の入力。
   *
   * @param name お名前
   * @param phone 電話番号
   * @param email メールアドレス。なくてもよい
   */
  public record CustomerInput(String name, String phone, String email) {

    @Override
    public String toString() {
      return "CustomerInput[***]";
    }
  }

  @Override
  public String toString() {
    return "OrderInput[***]";
  }
}
