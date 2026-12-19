package com.example.bouquet.ordering.application;

import java.util.List;

/**
 * 注文の内容の写し（CT4）。確認の画面で示し、確定のときにそのまま渡す。
 *
 * @param bouquetName 花束名
 * @param price 税込みの価格（円）
 * @param materials 構成
 */
public record Quote(String bouquetName, int price, List<Material> materials) {

  /**
   * 構成の行。
   *
   * @param materialId 花材の番号
   * @param materialName 花材名
   * @param quantity 本数
   */
  public record Material(String materialId, String materialName, int quantity) {}

  /** 構成を、あとから変えられない並びにする。 */
  public Quote {
    materials = List.copyOf(materials);
  }
}
