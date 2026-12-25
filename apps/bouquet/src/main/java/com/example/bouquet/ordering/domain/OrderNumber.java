package com.example.bouquet.ordering.domain;

import java.util.Optional;
import java.util.regex.Pattern;

/**
 * 受注番号。
 *
 * @param value 1 から始まる数。0 は、まだ 1 つも配っていないことを表す
 */
public record OrderNumber(int value) {

  private static final String PREFIX = "A-";

  /** 画面から届く受注番号の形。数字は ASCII だけ。 */
  private static final Pattern SHAPE = Pattern.compile("A-[0-9]{4,9}");

  /** 次に配る番号（BR4.4）。 */
  public OrderNumber next() {
    return new OrderNumber(Math.addExact(value, 1));
  }

  /** 画面と保存先で使う形。4 桁になるまで前を 0 で埋め、9999 の次は 5 桁にする。 */
  public String text() {
    return PREFIX + "%04d".formatted(value);
  }

  /** {@link #text()} の形から読む。 */
  public static OrderNumber of(String text) {
    return new OrderNumber(Integer.parseInt(text.substring(PREFIX.length())));
  }

  /**
   * 画面から届いた文字を読む（SD30）。「A-」と 4 桁から 9 桁の数字で、{@link #text()} に戻すと同じになるものだけを受け付ける。
   * 形が合わなければ空を返し、保存先を読まずに「見つからない」にできる。
   */
  public static Optional<OrderNumber> parse(String text) {
    if (text == null || !SHAPE.matcher(text).matches()) {
      return Optional.empty();
    }
    OrderNumber number = of(text);
    return number.text().equals(text) ? Optional.of(number) : Optional.empty();
  }
}
