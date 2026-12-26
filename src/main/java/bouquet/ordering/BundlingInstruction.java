package bouquet.ordering;

import bouquet.ordering.calculation.InstructionLine;
import bouquet.ordering.calculation.ProductInstruction;
import bouquet.stockplanning.calculation.ShortItem;
import java.time.LocalDate;
import java.util.List;

/**
 * 結束指示（S7）。選んだ出荷日の受付済みの受注を、商品ごとに示す。
 *
 * @param today 出荷日が今日か。今日のときだけ、使う入荷分と足りない受注を示す
 * @param itemTotals 使う単品ごとの合計
 * @param sufficient 足りる受注（今日のとき）。今日でなければ全部の受注
 * @param insufficient 足りない受注（今日のときだけ）
 * @param lotUses 使う入荷分（今日のときだけ）
 * @param overdue 出荷日を過ぎた日を選んだとき、記録のない受注（結束できない）
 */
public record BundlingInstruction(
    LocalDate shipDate,
    boolean today,
    List<ProductInstruction> products,
    List<InstructionLine> itemTotals,
    List<Row> sufficient,
    List<Row> insufficient,
    List<LotUse> lotUses,
    List<Row> overdue) {

  /** 受注 1 件の行。足りない単品は、足りない受注だけに入る。 */
  public record Row(
      String orderNumber,
      String productCode,
      String productName,
      int version,
      String status,
      List<ShortItem> shortItems) {}

  /** 使う入荷分。入荷日と本数。 */
  public record LotUse(String itemCode, String lotId, LocalDate arrivalDate, int quantity) {}
}
