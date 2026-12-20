package com.example.bouquet.shared;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Optional;

/** 画面から届いた文字の、共通の整え方。 */
public final class InputText {

  private InputText() {}

  /** 前後の空白（全角を含む）を除く。届かなかった値は、空の文字として扱う。 */
  public static String strip(String text) {
    return text == null ? "" : text.strip();
  }

  /** 日付の欄の文字を読む。日付として読めなければ空。 */
  public static Optional<LocalDate> date(String text) {
    try {
      return Optional.of(LocalDate.parse(text));
    } catch (DateTimeParseException notDate) {
      return Optional.empty();
    }
  }
}
