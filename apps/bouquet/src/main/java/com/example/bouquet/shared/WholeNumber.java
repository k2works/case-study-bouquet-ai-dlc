package com.example.bouquet.shared;

import java.util.OptionalInt;
import java.util.regex.Pattern;

/** 画面から文字で届いた、0 以上の整数を読む（SD4）。 */
public final class WholeNumber {

  /** 半角の数字だけ。long で読める桁数までにする。 */
  private static final Pattern DIGITS = Pattern.compile("[0-9]{1,18}");

  private WholeNumber() {}

  /** 0 以上の整数として読む。ほかの文字があるか、int に入らない大きさなら空。 */
  public static OptionalInt parse(String text) {
    if (!DIGITS.matcher(text).matches()) {
      return OptionalInt.empty();
    }
    long value = Long.parseLong(text);
    return value <= Integer.MAX_VALUE ? OptionalInt.of((int) value) : OptionalInt.empty();
  }

  /** 1 以上の整数として読めるか。 */
  public static boolean isPositive(String text) {
    return parse(text).orElse(0) > 0;
  }
}
