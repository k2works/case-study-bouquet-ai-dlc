package com.example.bouquet.stock.domain.model.itemstock;

import java.time.LocalDate;

/**
 * 確保の結果
 *
 * <p>受け付けたか、拒否したか。拒否は通常の結果であり、例外にしない。拒否のときは、最初に足りなくなる日を示す。
 */
public sealed interface ReserveResult {

    record Accepted() implements ReserveResult {
    }

    record Rejected(LocalDate firstShortageDate) implements ReserveResult {
    }
}
