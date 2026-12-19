package com.example.bouquet.productcatalog.application;

import com.example.bouquet.productcatalog.domain.Material;

/**
 * ほかの部品に見せる花材（CT2）。
 *
 * @param materialId 花材の番号
 * @param name 花材名
 * @param shelfLifeDays 品質維持日数
 * @param version 版の番号
 */
public record MaterialView(String materialId, String name, int shelfLifeDays, int version) {

  static MaterialView of(Material material) {
    return new MaterialView(
        material.materialId(), material.name(), material.shelfLifeDays(), material.version());
  }
}
