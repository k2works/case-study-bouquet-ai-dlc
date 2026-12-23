package com.bouquet.inventory.parts;

import java.time.LocalDate;

/** 入荷日ごとの在庫です（契約 C6）。数量は 0 以上です。 */
public record LotQuantity(LocalDate arrivedOn, int quantity) {}
