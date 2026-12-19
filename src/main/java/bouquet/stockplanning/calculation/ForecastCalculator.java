package bouquet.stockplanning.calculation;

import bouquet.stockplanning.calculation.DayForecast.Remaining;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * 日別の在庫予定の計算（BR5）。
 *
 * <p>読み取った値だけを受け取り、保存もデータベースも知らない。本数の合計があふれたら、誤った数を返さずに失敗する。
 */
public final class ForecastCalculator {
  /** 使う順番。入荷日の古い順、次に期限の早い順、次に番号の順。 */
  private static final Comparator<Lot> USE_ORDER =
      Comparator.comparing(Lot::arrivalDate)
          .thenComparing(Lot::expiryDate)
          .thenComparing(Lot::number);

  private ForecastCalculator() {}

  /** 期限を過ぎたのに、廃棄の記録がない本数。 */
  public static int expiredUnrecorded(LocalDate today, List<Lot> lots) {
    return total(lots.stream().filter(lot -> lot.expiryDate().isBefore(today)).toList());
  }

  /**
   * from から days 日分の在庫予定を返す。from が先の日でも、今日から順に数える。
   *
   * @param shelfLifeDays 入荷予定の分の期限を決める、今の品質維持可能日数。入荷済みの分には使わない
   */
  public static List<DayForecast> calculate(
      LocalDate today,
      LocalDate from,
      int days,
      int shelfLifeDays,
      List<Lot> lots,
      List<Arrival> arrivals,
      List<Use> uses) {
    var arrivalsByDate = new HashMap<LocalDate, List<Lot>>();
    for (var arrival : arrivals) {
      var expiry = arrival.date().plusDays(shelfLifeDays);
      arrivalsByDate
          .computeIfAbsent(arrival.date(), date -> new ArrayList<>())
          .add(new Lot(arrival.number(), arrival.date(), expiry, arrival.quantity()));
    }
    var usesByDate = new HashMap<LocalDate, Integer>();
    uses.forEach(use -> usesByDate.merge(use.date(), use.quantity(), Math::addExact));

    var stock = new ArrayList<>(lots);
    stock.removeIf(lot -> lot.expiryDate().isBefore(today));
    var result = new ArrayList<DayForecast>();
    var end = from.plusDays(days);
    for (var date = today; date.isBefore(end); date = date.plusDays(1)) {
      var arrived = arrivalsByDate.getOrDefault(date, List.of());
      stock.addAll(arrived);
      stock.sort(USE_ORDER);
      var used = usesByDate.getOrDefault(date, 0);
      var shortage = use(stock, used);
      var wasted = waste(stock, date);
      if (!date.isBefore(from)) {
        result.add(
            new DayForecast(date, total(arrived), used, remainingOf(stock), wasted, shortage));
      }
    }
    return List.copyOf(result);
  }

  /** 古い分から使い、足りない本数を返す。 */
  private static int use(List<Lot> stock, int quantity) {
    var rest = quantity;
    while (rest > 0 && !stock.isEmpty()) {
      var oldest = stock.getFirst();
      if (oldest.quantity() > rest) {
        stock.set(0, withQuantity(oldest, oldest.quantity() - rest));
        return 0;
      }
      rest -= oldest.quantity();
      stock.removeFirst();
    }
    return rest;
  }

  /** その日が期限の分の残りを取り除き、本数を返す。 */
  private static int waste(List<Lot> stock, LocalDate date) {
    var expiring = stock.stream().filter(lot -> lot.expiryDate().equals(date)).toList();
    stock.removeIf(lot -> lot.expiryDate().equals(date));
    return total(expiring);
  }

  private static List<Remaining> remainingOf(List<Lot> stock) {
    Map<LocalDate, Integer> byArrivalDate = new TreeMap<>();
    stock.forEach(lot -> byArrivalDate.merge(lot.arrivalDate(), lot.quantity(), Math::addExact));
    return byArrivalDate.entrySet().stream()
        .map(entry -> new Remaining(entry.getKey(), entry.getValue()))
        .toList();
  }

  private static Lot withQuantity(Lot lot, int quantity) {
    return new Lot(lot.number(), lot.arrivalDate(), lot.expiryDate(), quantity);
  }

  private static int total(List<Lot> lots) {
    return lots.stream().mapToInt(Lot::quantity).reduce(0, Math::addExact);
  }
}
