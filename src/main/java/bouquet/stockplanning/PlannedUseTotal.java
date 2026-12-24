package bouquet.stockplanning;

/**
 * 受注 1 件の使用予定の行数と本数の合計（K7 の plannedUseTotals）。受注側の材料の写しと突き合わせる確認に使う。
 *
 * @param rows 使用予定の行数
 * @param quantity 本数の合計
 */
public record PlannedUseTotal(String orderNumber, int rows, int quantity) {}
