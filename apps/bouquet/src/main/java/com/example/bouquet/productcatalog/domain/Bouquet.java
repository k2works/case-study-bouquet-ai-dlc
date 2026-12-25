package com.example.bouquet.productcatalog.domain;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

/**
 * 花束。得意先が選ぶ商品。
 *
 * @param bouquetId 花束の番号。意味を持たない文字
 * @param name 花束名
 * @param price 税込みの価格（円）
 * @param recipe 構成。入力した順
 * @param listed 商品一覧に出すか
 * @param photo 写真の、中身を除いた内容。なければ空（U3）
 * @param changedAt 最後に直した日時。一度も直していなければ空（U3）
 * @param version 版の番号
 */
public record Bouquet(
    String bouquetId,
    String name,
    int price,
    List<RecipeLine> recipe,
    boolean listed,
    Optional<BouquetPhoto> photo,
    Optional<OffsetDateTime> changedAt,
    int version) {

  /** 構成を、あとから変えられない並びにする。 */
  public Bouquet {
    recipe = List.copyOf(recipe);
  }

  /** 写真がなく、一度も直していない花束。 */
  public Bouquet(
      String bouquetId,
      String name,
      int price,
      List<RecipeLine> recipe,
      boolean listed,
      int version) {
    this(bouquetId, name, price, recipe, listed, Optional.empty(), Optional.empty(), version);
  }

  /** 構成の花材の番号。 */
  public List<String> materialIds() {
    return recipe.stream().map(RecipeLine::materialId).toList();
  }
}
