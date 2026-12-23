package bouquet.stockplanning;

/**
 * 期限が来た入荷分（S3-2）。
 *
 * @param isOverdue 期限が過ぎているか。今日が期限なら「いいえ」
 */
public record ExpiredLot(StockLot lot, String itemName, boolean isOverdue) {}
