package bouquet.catalog;

/**
 * 仕入先の一覧の 1 行。
 *
 * @param itemCount 単品の種類の数
 */
public record SupplierSummary(SupplierRecord supplier, int itemCount) {}
