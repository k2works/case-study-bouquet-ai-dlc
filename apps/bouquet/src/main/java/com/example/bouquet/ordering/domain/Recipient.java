package com.example.bouquet.ordering.domain;

/**
 * 届け先。個人情報なので、文字にしても中身を出さない（BR9.1）。
 *
 * @param name お名前
 * @param address 住所
 * @param phone 電話番号
 */
public record Recipient(String name, String address, String phone) {

  /** 前後の空白を除く。 */
  public Recipient {
    name = OrderText.normalize(name);
    address = OrderText.normalize(address);
    phone = OrderText.normalize(phone);
  }

  @Override
  public String toString() {
    return "Recipient[***]";
  }
}
