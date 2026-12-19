package com.example.bouquet.shared;

/** 画面から届いた文字の、共通の整え方。 */
public final class InputText {

  private InputText() {}

  /** 前後の空白（全角を含む）を除く。届かなかった値は、空の文字として扱う。 */
  public static String strip(String text) {
    return text == null ? "" : text.strip();
  }
}
