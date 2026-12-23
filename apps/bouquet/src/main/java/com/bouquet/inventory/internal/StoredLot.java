package com.bouquet.inventory.internal;

import java.time.LocalDate;

/** 数えた日の朝に、入荷日ごとに残っていた数量です（StockLot）。 */
record StoredLot(LocalDate arrivedOn, int quantity) {}
