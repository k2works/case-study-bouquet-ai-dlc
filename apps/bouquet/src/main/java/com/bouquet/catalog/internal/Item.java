package com.bouquet.catalog.internal;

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
    String supplierName) {}
