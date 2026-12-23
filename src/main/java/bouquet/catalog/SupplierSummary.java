package bouquet.catalog;

/**
 * 仕入先の一覧の 1 行。
 *
 * @param itemCount 単品の種類の数。停止中のものを含む
 * @param stoppedItemCount そのうち、停止中の単品の種類の数
 */
public record SupplierSummary(SupplierRecord supplier, int itemCount, int stoppedItemCount) {}
