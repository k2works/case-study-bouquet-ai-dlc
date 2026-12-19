package com.bouquet.catalog.screen;

/** 単品の登録の入力です。数も、入れられた文字のまま受け取ります。 */
public record ItemRegistration(
    String name,
    String shelfLifeDays,
    String purchaseUnit,
    String leadTimeDays,
    String supplierName) {}
