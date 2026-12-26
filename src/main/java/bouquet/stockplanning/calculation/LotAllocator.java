package bouquet.stockplanning.calculation;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 結束で使う入荷分の割り当て（BR40.2）。保存、画面、時計を知らない。今日は引数で受ける。
 *
 * <p>受注は渡された順（注文番号の順）に 1 件ずつ割り当てる。使える入荷分は、入荷日の古い順に使う。足りない受注は、何も使わずに飛ばし、次の受注の
 * 割り当てには影響しない。同じ単品を使う受注の間で、入荷分を取り合う。
 */
public final class LotAllocator {
  private LotAllocator() {}

  /**
   * 割り当てる。
   *
   * @param today 日本時間の今日。期限の当日は使える。入荷日が今日より後の入荷分は使わない
   * @param orders 注文番号の順に並んだ受注。各受注の単品は、重ならない
   * @param lots 入荷分。順は問わない
   */
  public static LotAllocation allocate(
      LocalDate today, List<OrderNeed> orders, List<AvailableLot> lots) {
    var remaining = new HashMap<String, Integer>();
    var byItem = new HashMap<String, List<AvailableLot>>();
    lots.stream()
        .filter(lot -> lot.remaining() > 0)
        .filter(lot -> !lot.expiryDate().isBefore(today))
        .filter(lot -> !lot.arrivalDate().isAfter(today))
        .sorted(Comparator.comparing(AvailableLot::arrivalDate).thenComparing(AvailableLot::lotId))
        .forEach(lot -> {
          remaining.put(lot.lotId(), lot.remaining());
          byItem.computeIfAbsent(lot.itemCode(), code -> new ArrayList<>()).add(lot);
        });
    var allocated = new ArrayList<OrderAllocation>();
    var skipped = new ArrayList<OrderShortfall>();
    for (var order : orders) {
      var missing = shortOf(order, byItem, remaining);
      if (!missing.isEmpty()) {
        skipped.add(new OrderShortfall(order.orderNumber(), missing));
        continue;
      }
      var pieces = new ArrayList<LotPiece>();
      for (var need : order.needs()) {
        var left = need.quantity();
        for (var lot : byItem.getOrDefault(need.itemCode(), List.of())) {
          if (left == 0) {
            break;
          }
          var take = Math.min(left, remaining.get(lot.lotId()));
          if (take > 0) {
            remaining.merge(lot.lotId(), -take, Integer::sum);
            pieces.add(new LotPiece(lot.lotId(), need.itemCode(), lot.arrivalDate(), take));
            left -= take;
          }
        }
      }
      allocated.add(new OrderAllocation(order.orderNumber(), List.copyOf(pieces)));
    }
    return new LotAllocation(List.copyOf(allocated), List.copyOf(skipped));
  }

  private static List<ShortItem> shortOf(
      OrderNeed order, Map<String, List<AvailableLot>> byItem, Map<String, Integer> remaining) {
    var found = new ArrayList<ShortItem>();
    for (var need : order.needs()) {
      var available =
          byItem.getOrDefault(need.itemCode(), List.of()).stream()
              .mapToInt(lot -> remaining.get(lot.lotId()))
              .sum();
      if (available < need.quantity()) {
        found.add(new ShortItem(need.itemCode(), need.quantity() - available));
      }
    }
    return List.copyOf(found);
  }
}
