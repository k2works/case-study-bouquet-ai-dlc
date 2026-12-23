package bouquet.purchasing;

import bouquet.stockplanning.StockLot;

/**
 * 入荷の結果（BR24.5）。
 *
 * @param difference 予定との差。同じ本数なら空
 */
public record Receipt(PurchaseOrder order, StockLot lot, String difference) {}
