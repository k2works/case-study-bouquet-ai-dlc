package bouquet.cli;

import bouquet.ordering.BundlingGap;
import bouquet.ordering.DeliveryChangeGap;
import bouquet.ordering.OrderTotal;
import bouquet.ordering.Ordering;
import bouquet.shared.BusinessCalendar;
import bouquet.shared.Result;
import bouquet.stockplanning.PlannedUseTotal;
import bouquet.stockplanning.StockPlanning;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.TreeSet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 受注の材料の写しと、在庫予定の使用予定のずれを数える（BR31.10、AC3.2.2）。読み取りだけで、何も変えない。
 *
 * <p>数える範囲は、受付済みで出荷日が今日以降の受注と、出荷日が今日以降の使用予定。確認用の番号（CHECK-）は数えない。
 */
@Component
class CheckOrders implements bouquet.privacy.ReconciliationCheck {
  /** ずれがあったときの、断りの理由。details にずれの一覧の文を入れる。 */
  static final String GAP = "reconciliation-gap";

  private static final Logger LOG = LoggerFactory.getLogger(CheckOrders.class);

  private final Ordering ordering;
  private final StockPlanning stockPlanning;
  private final BusinessCalendar calendar;

  CheckOrders(Ordering ordering, StockPlanning stockPlanning, BusinessCalendar calendar) {
    this.ordering = ordering;
    this.stockPlanning = stockPlanning;
    this.calendar = calendar;
  }

  @Override
  public Result<String> run() {
    var today = calendar.today();
    var orders = new HashMap<String, OrderTotal>();
    ordering.acceptedTotals(today).forEach(total -> orders.put(total.orderNumber(), total));
    var uses = new HashMap<String, PlannedUseTotal>();
    stockPlanning.plannedUseTotals(today).forEach(total -> uses.put(total.orderNumber(), total));

    var gaps = new ArrayList<String>();
    var numbers = new TreeSet<String>();
    numbers.addAll(orders.keySet());
    numbers.addAll(uses.keySet());
    for (var number : numbers) {
      var gap = describe(number, orders.get(number), uses.get(number));
      if (gap != null) {
        gaps.add(gap);
      }
    }
    // U6: 届け日の変更の履歴と受注の届け日のずれ。受付済み以外や過去の受注も含めて数える。
    for (var gap : ordering.deliveryChangeGaps()) {
      gaps.add(describe(gap));
    }
    // U7: 結束の記録と受注のずれ（結束済みで入荷分の記録がない、本数が合わない、記録だけが残る、使用予定が残る）。
    for (var gap : ordering.bundlingGaps()) {
      gaps.add(describe(gap));
    }
    if (gaps.isEmpty()) {
      return Result.done("受注 %d件 と使用予定 %d件 に、ずれはありません。\n".formatted(orders.size(), uses.size()));
    }
    LOG.atError()
        .addKeyValue("event", "order.reconciliation-gap")
        .addKeyValue("count", gaps.size())
        .addKeyValue("orderNumbers", String.join(",", firstTen(gaps)))
        .log("受注と使用予定にずれがあります。");
    return Result.refused(GAP, String.join("\n", gaps) + "\n");
  }

  private static List<String> firstTen(List<String> gaps) {
    return gaps.stream().limit(10).map(gap -> gap.substring(0, gap.indexOf(' '))).toList();
  }

  private static String describe(BundlingGap gap) {
    return gap.orderNumber()
        + switch (gap.kind()) {
          case BundlingGap.RECORD_MISSING -> " 結束済みなのに、入荷分の記録がありません";
          case BundlingGap.QUANTITY_MISMATCH -> " 結束の記録の本数が、受注の材料の本数と合いません";
          case BundlingGap.RECORD_ORPHAN -> " 結束済みでないのに、結束の記録があります";
          case BundlingGap.PLANNED_USE_LEFT -> " 結束済みか出荷できずなのに、使用予定が残っています";
          default -> " 結束の整合にずれがあります（" + gap.kind() + "）";
        };
  }

  private static String describe(DeliveryChangeGap gap) {
    return gap.orderNumber()
        + (gap.kind().equals(DeliveryChangeGap.MISMATCH)
            ? " 届け日の履歴と受注の届け日が合いません"
            : " 届け日の履歴の通し番号か前の日が続いていません");
  }

  private static String describe(String number, OrderTotal order, PlannedUseTotal use) {
    if (use == null) {
      return number + " 使用予定がありません（材料 %d行 %d本）".formatted(order.rows(), order.quantity());
    }
    if (order == null) {
      return number + " 受注がない使用予定です（%d行 %d本）".formatted(use.rows(), use.quantity());
    }
    if (order.rows() != use.rows() || order.quantity() != use.quantity()) {
      return number
          + " 受注は %d行 %d本、使用予定は %d行 %d本です"
              .formatted(order.rows(), order.quantity(), use.rows(), use.quantity());
    }
    return null;
  }
}
