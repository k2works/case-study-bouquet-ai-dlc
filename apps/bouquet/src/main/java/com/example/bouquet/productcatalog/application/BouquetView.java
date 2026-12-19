package com.example.bouquet.productcatalog.application;

import com.example.bouquet.productcatalog.domain.Bouquet;
import java.util.List;

/**
 * ほかの部品に見せる花束（CT2）。
 *
 * @param bouquetId 花束の番号
 * @param name 花束名
 * @param price 税込みの価格（円）
 * @param recipe 構成
 * @param listed 商品一覧に出すか
 * @param version 版の番号
 */
public record BouquetView(
    String bouquetId, String name, int price, List<Line> recipe, boolean listed, int version) {

  /**
   * 構成の行。
   *
   * @param materialId 花材の番号
   * @param quantity 本数
   */
  public record Line(String materialId, int quantity) {}

  static BouquetView of(Bouquet bouquet) {
    return new BouquetView(
        bouquet.bouquetId(),
        bouquet.name(),
        bouquet.price(),
        bouquet.recipe().stream()
            .map(line -> new Line(line.materialId(), line.quantity()))
            .toList(),
        bouquet.listed(),
        bouquet.version());
  }
}
