package com.example.bouquet.staffaccess.application;

import java.util.Arrays;

/** ログイン名から作った鍵の値（SD36）。名前の文字は持たない。 */
final class LoginNameKey {

  private final byte[] value;

  LoginNameKey(byte[] value) {
    this.value = value.clone();
  }

  /** 値のバイト数。 */
  int length() {
    return value.length;
  }

  @Override
  public boolean equals(Object other) {
    return other instanceof LoginNameKey key && Arrays.equals(value, key.value);
  }

  @Override
  public int hashCode() {
    return Arrays.hashCode(value);
  }

  /** 記録に、名前から作った値も出さない。 */
  @Override
  public String toString() {
    return "LoginNameKey[非表示]";
  }
}
