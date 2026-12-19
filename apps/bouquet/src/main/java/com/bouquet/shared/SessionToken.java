package com.bouquet.shared;

/**
 * ブラウザーが持つ、ログインの状態の番号です。ログに出ないように、文字にしても中身を見せません（BR1.4）。
 *
 * @param value 番号。ログインしていなければ空
 */
public record SessionToken(String value) {

  /** ログインしていないことを表します。 */
  public static final SessionToken NONE = new SessionToken("");

  public SessionToken {
    value = value == null ? "" : value;
  }

  public boolean isPresent() {
    return !value.isEmpty();
  }

  @Override
  public String toString() {
    return "SessionToken[***]";
  }
}
