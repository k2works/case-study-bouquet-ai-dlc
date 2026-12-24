package bouquet.ordering;

/**
 * 確定の結果。
 *
 * @param isDuplicate 同じ送信ごとの番号の 2 回目以降で、1 回目の結果を返した
 */
public record Confirmed(Order order, boolean isDuplicate) {}
