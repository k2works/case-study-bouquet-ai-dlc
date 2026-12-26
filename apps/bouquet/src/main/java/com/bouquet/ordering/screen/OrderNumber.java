package com.bouquet.ordering.screen;

import java.util.Optional;
import java.util.regex.Pattern;

/** 注文番号です。受け付けた順の通し番号です（BR4.7）。 */
public record OrderNumber(long value) {

  private static final Pattern DIGITS = Pattern.compile("[0-9]{1,18}");

  /** 画面に出す形です。5 桁になるまで前に 0 を付け、6 桁からはそのままです。 */
  public String display() {
    return "%05d".formatted(value);
  }

  /** 画面に出す形から読み取ります。注文番号になり得ないものなら空です。 */
  public static Optional<OrderNumber> parse(String text) {
    if (text == null || !DIGITS.matcher(text).matches()) {
      return Optional.empty();
    }
    return Optional.of(new OrderNumber(Long.parseLong(text))).filter(number -> number.value > 0);
  }
}
