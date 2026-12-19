package com.example.bouquet.productcatalog.application;

import java.util.List;

/**
 * 花束の登録に渡す値（CT3）。数も、届いた文字のまま渡す（SD4）。
 *
 * @param name 花束名
 * @param price 税込みの価格
 * @param recipe 構成の行
 * @param listed 商品一覧に出すか
 */
public record BouquetInput(String name, String price, List<Line> recipe, boolean listed) {

  /**
   * 構成の行。
   *
   * @param materialId 選んだ花材の番号
   * @param quantity 本数
   */
  public record Line(String materialId, String quantity) {}
}
