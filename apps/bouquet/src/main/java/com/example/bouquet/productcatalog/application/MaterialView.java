package com.example.bouquet.productcatalog.application;

import com.example.bouquet.productcatalog.domain.Material;
import java.time.OffsetDateTime;
import java.util.Optional;

/**
 * ほかの部品に見せる花材（CT2）。
 *
 * @param materialId 花材の番号
 * @param name 花材名
 * @param shelfLifeDays 品質維持日数
 * @param changedAt 最後に直した日時。一度も直していなければ空（U3）
 * @param version 版の番号
 */
public record MaterialView(
    String materialId,
    String name,
    int shelfLifeDays,
    Optional<OffsetDateTime> changedAt,
    int version) {

  /** 一度も直していない花材。 */
  public MaterialView(String materialId, String name, int shelfLifeDays, int version) {
    this(materialId, name, shelfLifeDays, Optional.empty(), version);
  }

  static MaterialView of(Material material) {
    return new MaterialView(
        material.materialId(),
        material.name(),
        material.shelfLifeDays(),
        material.changedAt(),
        material.version());
  }
}
