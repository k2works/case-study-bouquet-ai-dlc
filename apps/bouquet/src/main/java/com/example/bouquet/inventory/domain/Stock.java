package com.example.bouquet.inventory.domain;

import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;

/**
 * 1 つの花材の、現在の在庫。記録がないことは「在庫が未入力」を表す（BR6.4）。
 *
 * @param materialId 花材の番号
 * @param lots 入荷分。入荷日の早い順。1 つもなければ 0 本
 * @param countedAt 在庫を入力した日時
 * @param changedAt 最後に変えた日時
 * @param version 版の番号
 */
public record Stock(
    String materialId,
    List<Lot> lots,
    OffsetDateTime countedAt,
    OffsetDateTime changedAt,
    int version) {

  /** 入荷分を、入荷日の早い順に並べる。 */
  public Stock {
    lots = lots.stream().sorted(Comparator.comparing(Lot::arrivedOn)).toList();
  }
}
