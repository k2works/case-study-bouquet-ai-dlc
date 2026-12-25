package com.example.bouquet.productcatalog.domain;

import java.time.OffsetDateTime;
import java.util.Optional;

/**
 * 花材。花束の材料になる花や葉。
 *
 * @param materialId 花材の番号。意味を持たない文字
 * @param name 花材名
 * @param shelfLifeDays 品質維持日数
 * @param changedAt 最後に直した日時。一度も直していなければ空（U3）
 * @param version 版の番号
 */
public record Material(
    String materialId,
    String name,
    int shelfLifeDays,
    Optional<OffsetDateTime> changedAt,
    int version) {

  /** 一度も直していない花材。 */
  public Material(String materialId, String name, int shelfLifeDays, int version) {
    this(materialId, name, shelfLifeDays, Optional.empty(), version);
  }
}
