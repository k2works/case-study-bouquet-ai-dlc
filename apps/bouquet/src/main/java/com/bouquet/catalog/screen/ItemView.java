package com.bouquet.catalog.screen;

/** 一覧に出す単品です（契約 C3）。 */
public record ItemView(
    long itemId,
    String name,
    int shelfLifeDays,
    int purchaseUnit,
    int leadTimeDays,
    String supplierName) {}
