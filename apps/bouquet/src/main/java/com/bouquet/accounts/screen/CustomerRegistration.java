package com.bouquet.accounts.screen;

/** 会員登録の入力です。ログに出ないように、文字にしても中身を見せません（BR1.4）。 */
public record CustomerRegistration(String name, String email, String phone, String password) {

  @Override
  public String toString() {
    return "CustomerRegistration[***]";
  }
}
