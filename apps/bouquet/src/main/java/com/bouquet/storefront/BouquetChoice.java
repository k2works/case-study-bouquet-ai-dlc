package com.bouquet.storefront;

import com.bouquet.web.FormInput;
import java.util.regex.Pattern;

/**
 * 商品一覧で選んだ花束です。ログインの前後で引き継ぎます（BR4.1）。
 *
 * @param bouquetId 花束の番号。番号になり得ない値が送られたときは、空の文字
 */
public record BouquetChoice(String bouquetId) {

  private static final Pattern DIGITS = Pattern.compile("[0-9]{1,18}");

  /** 花束を選んでいないことを表します。 */
  static final BouquetChoice NONE = new BouquetChoice("");

  /** 花束の番号のほかの値は受け付けません。戻り先に、よそのアドレスを入れさせないためです。 */
  static BouquetChoice in(FormInput form) {
    String text = form.get("bouquetId");
    return DIGITS.matcher(text).matches() ? new BouquetChoice(text) : NONE;
  }

  public boolean isPresent() {
    return !bouquetId.isEmpty();
  }

  boolean is(long id) {
    return isPresent() && Long.parseLong(bouquetId) == id;
  }

  /** アドレスの後ろに付ける形です。 */
  String query() {
    return isPresent() ? "?bouquetId=" + bouquetId : "";
  }

  /** 選んだ花束の注文の画面です。選んでいなければ商品一覧です。 */
  String orderAddress() {
    return isPresent() ? "/orders/new" + query() : "/";
  }
}
