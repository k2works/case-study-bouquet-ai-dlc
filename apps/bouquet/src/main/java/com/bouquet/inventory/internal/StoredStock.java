package com.bouquet.inventory.internal;

import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * 単品 1 つの、最後に数えた在庫の記録です（ItemStock）。
 *
 * @param version 保存のたびに 1 増える。記録がないことは版 0 と数える（BR26.2）
 * @param updatedByName 保存したときの氏名の写し
 */
record StoredStock(
    int version,
    LocalDate countedOn,
    OffsetDateTime updatedAt,
    long updatedByStaffId,
    String updatedByName) {}
