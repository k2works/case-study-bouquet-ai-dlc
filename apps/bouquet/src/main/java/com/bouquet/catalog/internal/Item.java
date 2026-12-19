package com.bouquet.catalog.internal;

import java.time.LocalDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

/**
 * 花束の材料になる単品です。
 *
 * @param itemId 保存する前は null。登録した順に増える
 * @param shelfLifeDays 品質維持日数
 * @param purchaseUnit 購入単位
 * @param leadTimeDays リードタイム
 * @param supplierName 仕入先
 */
@Table(schema = "catalog", name = "item")
record Item(
    @Id Long itemId,
    String name,
    int shelfLifeDays,
    int purchaseUnit,
    int leadTimeDays,
    String supplierName) {

  /** 使える最後の日は、入荷日に品質維持日数を足した日です（BR3.4）。 */
  LocalDate usableUntil(LocalDate arrivedOn) {
    return arrivedOn.plusDays(shelfLifeDays);
  }

  /** 発注した場合の入荷日は、発注日にリードタイムを足した日です（BR3.5）。 */
  LocalDate arrivesOn(LocalDate orderedOn) {
    return orderedOn.plusDays(leadTimeDays);
  }
}
