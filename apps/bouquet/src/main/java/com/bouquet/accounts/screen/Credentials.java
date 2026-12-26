package com.bouquet.accounts.screen;

/** ログインの入力です。ログに出ないように、文字にしても中身を見せません（BR1.4）。 */
public record Credentials(String email, String password) {

  @Override
  public String toString() {
    return "Credentials[***]";
  }
}
