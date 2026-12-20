package com.example.bouquet.inventory.application;

/**
 * 届いた花材を在庫に移すときの入力（CT7）。入荷日、本数、答えは、届いた文字のまま渡す。
 *
 * @param materialId 花材の番号
 * @param arrivalId 届いた予定の番号
 * @param arrivedOn 実際に届いた日
 * @param quantity 実際に届いた本数
 * @param alreadyCounted 在庫を入力したときに、もう数えたか。yes か no。答えていなければ空
 * @param expectedStockVersion 画面を開いたときの、在庫の版の番号
 * @param expectedPlanVersion 画面を開いたときの、入荷予定の版の番号
 */
public record ReceiptInput(
    String materialId,
    String arrivalId,
    String arrivedOn,
    String quantity,
    String alreadyCounted,
    int expectedStockVersion,
    int expectedPlanVersion) {}
