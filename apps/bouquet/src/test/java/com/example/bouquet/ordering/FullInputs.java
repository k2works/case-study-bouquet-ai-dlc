package com.example.bouquet.ordering;

import com.example.bouquet.ordering.application.OrderInput;

/**
 * 上限いっぱいの入力（U4 の performance-requirements「上限いっぱいの入力」、Q9）。見た目の文字数も、符号の数も上限ちょうどにする。 見た目の 1
 * 文字は、文字に結合する記号を 3 つ重ねたもの（符号の数 4）。一部を絵文字の合わせ字（符号の数 5）にし、その分ほかの文字の記号を減らす。値はすべて架空。
 */
public final class FullInputs {

  /** 符号の数 4 の、見た目の 1 文字。 */
  private static final String HEAVY = "e\u0301\u0301\u0301";

  /** 符号の数 3 の、見た目の 1 文字。 */
  private static final String LIGHTER = "e\u0301\u0301";

  /** 符号の数 5 の、絵文字の合わせ字（家族）。 */
  private static final String FAMILY = "\ud83d\udc68\u200d\ud83d\udc69\u200d\ud83d\udc67";

  /** 名前。見た目 50 文字、符号 200。 */
  public static final String NAME = HEAVY.repeat(48) + FAMILY + LIGHTER;

  /** 住所とメッセージ。改行を 2 つ含む見た目 200 文字、符号 800。 */
  public static final String LINES =
      HEAVY.repeat(64)
          + FAMILY.repeat(2)
          + "\n"
          + HEAVY.repeat(64)
          + FAMILY.repeat(2)
          + "\n"
          + HEAVY.repeat(64)
          + FAMILY.repeat(2);

  /** メールアドレス。見た目 254 文字、符号 1,016。 */
  public static final String EMAIL =
      HEAVY.repeat(125) + FAMILY + "@" + HEAVY.repeat(125) + FAMILY.repeat(2);

  /** 電話番号。数字 11 個とハイフン 9 個の 20 文字。 */
  public static final String PHONE = "0-0-0-0-0-0-0-0-0-00";

  private FullInputs() {}

  /** すべての文字の欄を上限いっぱいにした入力。 */
  public static OrderInput order(String bouquetId, String deliveryDate) {
    return new OrderInput(
        bouquetId,
        deliveryDate,
        new OrderInput.RecipientInput(NAME, LINES, PHONE),
        LINES,
        new OrderInput.CustomerInput(NAME, PHONE, EMAIL));
  }
}
