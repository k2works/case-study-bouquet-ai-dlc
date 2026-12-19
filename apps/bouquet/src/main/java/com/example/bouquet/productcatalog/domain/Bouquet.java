package com.example.bouquet.productcatalog.domain;

import java.util.List;

/**
 * 花束。得意先が選ぶ商品。
 *
 * @param bouquetId 花束の番号。意味を持たない文字
 * @param name 花束名
 * @param price 税込みの価格（円）
 * @param recipe 構成。入力した順
 * @param listed 商品一覧に出すか
 * @param version 版の番号
 */
public record Bouquet(
    String bouquetId,
    String name,
    int price,
    List<RecipeLine> recipe,
    boolean listed,
    int version) {

  /** 構成を、あとから変えられない並びにする。 */
  public Bouquet {
    recipe = List.copyOf(recipe);
  }
}
