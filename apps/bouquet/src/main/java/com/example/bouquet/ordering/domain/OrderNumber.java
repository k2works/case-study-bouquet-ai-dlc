package com.example.bouquet.ordering.domain;

/**
 * 受注番号。
 *
 * @param value 1 から始まる数。0 は、まだ 1 つも配っていないことを表す
 */
public record OrderNumber(int value) {

  private static final String PREFIX = "A-";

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
}
