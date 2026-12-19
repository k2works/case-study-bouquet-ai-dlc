package com.example.bouquet.shared;

/** 見せてはいけない文字。うっかり文字にしても、中身が出ない（SD2）。 */
public final class SecretText {

  private final String value;

  private SecretText(String value) {
    this.value = value;
  }

  /** 文字を包む。null は空の文字として扱う。 */
  public static SecretText of(String value) {
    return new SecretText(value == null ? "" : value);
  }

  /** 中身を取り出す。照らし合わせと変換のときだけに使う。 */
  public String reveal() {
    return value;
  }

  @Override
  public String toString() {
    return "SecretText[非表示]";
  }
}
