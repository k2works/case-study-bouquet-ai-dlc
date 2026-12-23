package com.bouquet.ordering.screen;

/**
 * 受注一覧の条件とページです。アドレスの値を、送られた文字のまま受け取ります（BR19.2、BR19.3）。
 *
 * @param deliveryDate 届け日。yyyy-MM-dd。空なら指定なし
 * @param shippingDate 出荷日。yyyy-MM-dd。空なら指定なし
 * @param status 状態の名前（ACCEPTED か CANCELLED）。空なら指定なし
 * @param page ページの番号。空か数でなければ 1 ページ目
 */
public record OrderListFilter(
    String deliveryDate, String shippingDate, String status, String page) {

  /** 条件なし、1 ページ目です。 */
  public static OrderListFilter none() {
    return new OrderListFilter("", "", "", "");
  }
}
