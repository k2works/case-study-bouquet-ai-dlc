package bouquet.stockplanning;

/**
 * 単品に残っているものの数（K5 の getItemCounts）。
 *
 * @param stock 残っている本数
 * @param openOrders 使用予定がある受注の数
 * @param openPurchases 入荷予定がある発注の数
 */
public record ItemCounts(int stock, int openOrders, int openPurchases) {}
