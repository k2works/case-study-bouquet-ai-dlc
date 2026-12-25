package com.example.bouquet.productcatalog.domain;

import com.example.bouquet.shared.FieldError;
import com.example.bouquet.shared.WholeNumber;
import java.util.Optional;
import java.util.regex.Pattern;

/** 花材と花束に共通する、欄の値の決まり。 */
final class InputRules {

  /** 見た目の 1 文字（書記素のまとまり）。 */
  private static final Pattern GRAPHEME = Pattern.compile("\\X");

  private InputRules() {}

  /** 空なら required、決めた文字数より長ければ tooLong。前後の空白は除いたものを渡す。 */
  static Optional<FieldError> text(String field, String value, int limit) {
    if (value.isEmpty()) {
      return Optional.of(FieldError.required(field));
    }
    return length(value) > limit ? Optional.of(FieldError.tooLong(field, limit)) : Optional.empty();
  }

  /** 空なら required、1 以上の整数でなければ notPositiveInteger。前後の空白は除いたものを渡す。 */
  static Optional<FieldError> positive(String field, String value) {
    if (value.isEmpty()) {
      return Optional.of(FieldError.required(field));
    }
    return WholeNumber.isPositive(value)
        ? Optional.empty()
        : Optional.of(FieldError.notPositiveInteger(field));
  }

  /** 見た目の 1 文字を 1 と数える。 */
  static long length(String value) {
    return GRAPHEME.matcher(value).results().count();
  }
}
