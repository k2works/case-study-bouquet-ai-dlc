package bouquet.ordering.calculation;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;

/** 結束指示の組み立て（BR40.1、BR40.3）。保存、画面、時計を知らない。 */
public final class BundlingInstructionRules {
  /** 画面の 1 つの区切りの件数。 */
  public static final int SECTION_SIZE = 100;

  private BundlingInstructionRules() {}

  /** 商品ごとの、作る数と単品ごとの合計。商品コードの順、単品コードの順。 */
  public static List<ProductInstruction> byProduct(List<InstructionOrder> orders) {
    var names = new TreeMap<String, String>();
    var counts = new TreeMap<String, Integer>();
    var grouped = new TreeMap<String, List<InstructionOrder>>();
    for (var order : orders) {
      names.putIfAbsent(order.productCode(), order.productName());
      counts.merge(order.productCode(), 1, Integer::sum);
      grouped.computeIfAbsent(order.productCode(), code -> new ArrayList<>()).add(order);
    }
    return grouped.entrySet().stream()
        .map(entry ->
            new ProductInstruction(
                entry.getKey(),
                names.get(entry.getKey()),
                counts.get(entry.getKey()),
                itemTotals(entry.getValue())))
        .toList();
  }

  /** 単品ごとの本数の合計。単品コードの順。 */
  public static List<InstructionLine> itemTotals(List<InstructionOrder> orders) {
    var totals = new TreeMap<String, Integer>();
    for (var order : orders) {
      for (var line : order.lines()) {
        totals.merge(line.itemCode(), line.quantity(), Integer::sum);
      }
    }
    return totals.entrySet().stream()
        .map(entry -> new InstructionLine(entry.getKey(), entry.getValue()))
        .toList();
  }

  /** 割り当てで足りなかった受注の番号を受けて、足りる受注と足りない受注に分ける。 */
  public static InstructionSplit split(List<InstructionOrder> orders, Set<String> shortNumbers) {
    var sufficient = new ArrayList<InstructionOrder>();
    var insufficient = new ArrayList<InstructionOrder>();
    for (var order : orders) {
      (shortNumbers.contains(order.orderNumber()) ? insufficient : sufficient).add(order);
    }
    return new InstructionSplit(List.copyOf(sufficient), List.copyOf(insufficient));
  }

  /** 出荷日を過ぎても、出荷も出荷できずも記録されていない受注か（受付済みと結束済み）。 */
  public static boolean isOverdue(String status, LocalDate today, LocalDate shipDate) {
    var open = status.equals(OrderStates.ACCEPTED) || status.equals(OrderStates.BUNDLED);
    return open && shipDate.isBefore(today);
  }

  /** 表示の区切り。割り当ては日の全体で行い、ここは表示を分けるだけ。 */
  public static <T> List<List<T>> sections(List<T> items) {
    var sections = new ArrayList<List<T>>();
    for (var from = 0; from < items.size(); from += SECTION_SIZE) {
      sections.add(items.subList(from, Math.min(items.size(), from + SECTION_SIZE)));
    }
    return sections;
  }
}
