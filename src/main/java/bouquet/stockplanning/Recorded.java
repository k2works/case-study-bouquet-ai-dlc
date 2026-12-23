package bouquet.stockplanning;

/**
 * 記録した増減と、記録した後の入荷分。
 *
 * <p>同じ送信の印で 2 回目が届いたときは、1 回目で記録した内容を、断りの details として返す（NFR7.8）。
 */
public record Recorded(StockChange change, StockLot lot) {}
