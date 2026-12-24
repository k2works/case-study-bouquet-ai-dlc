package bouquet.ordering;

/**
 * 受付済みで出荷日が今日以降の受注 1 件の、材料の行数と本数の合計（K8 の acceptedTotals）。
 *
 * @param rows 材料の行数
 * @param quantity 本数の合計
 */
public record OrderTotal(String orderNumber, int rows, int quantity) {}
