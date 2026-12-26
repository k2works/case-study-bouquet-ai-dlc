package com.example.bouquet.stock.domain.model.itemstock;

/**
 * 出荷の消し込みの結果
 *
 * <p>消し込めたか、実在庫が足りないか。足りないことは通常の結果であり、例外にしない。足りないときは何も変えない。
 */
public sealed interface ConsumeResult {

    record Consumed() implements ConsumeResult {
    }

    /** 今日使えるロットの合計（{@code available}）が、確保の数量（{@code required}）に足りない。 */
    record Insufficient(int available, int required) implements ConsumeResult {
    }
}
