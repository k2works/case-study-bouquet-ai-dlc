package com.bouquet.inventory.internal;

import java.time.LocalDate;

/** これから届く予定の、入荷する日と数量です（ExpectedArrival）。 */
record StoredArrival(long arrivalId, LocalDate arrivesOn, int quantity) {}
