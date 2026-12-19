package com.example.bouquet.ordering.domain;

/**
 * 注文者。個人情報なので、文字にしても中身を出さない（BR9.1）。
 *
 * @param name お名前
 * @param phone 電話番号
 * @param email メールアドレス。なければ空の文字
 */
public record Customer(String name, String phone, String email) {

  /** 前後の空白を除く。 */
  public Customer {
    name = OrderText.normalize(name);
    phone = OrderText.normalize(phone);
    email = OrderText.normalize(email);
  }

  @Override
  public String toString() {
    return "Customer[***]";
  }
}
