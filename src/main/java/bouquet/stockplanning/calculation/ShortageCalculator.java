package bouquet.stockplanning.calculation;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * 不足、発注の最終日、廃棄の見込みの計算（BR17、BR19.2）。
 *
 * <p>日別の予定を受け取るだけで、保存も画面も知らない。
 */
public final class ShortageCalculator {
  /** 間に合わないものを先に、次に発注の最終日の近い順、同じ日は単品コード、日付の順（BR17.4）。 */
  private static final Comparator<Shortage> ORDER =
      Comparator.comparing(Shortage::inTime)
          .thenComparing(Shortage::orderDeadline)
          .thenComparing(Shortage::itemCode)
          .thenComparing(Shortage::date);

  private ShortageCalculator() {}

  /**
   * 日別の予定から、不足を日付の順に返す。
   *
   * @param ordersByDate 日ごとの、その単品を使う受注の番号。間に合わない不足にだけ付ける（BR17.2）
   */
  public static List<Shortage> shortages(
      String itemCode,
      LocalDate today,
      int leadTimeDays,
      List<DayForecast> days,
      Map<LocalDate, List<String>> ordersByDate) {
    var found = new ArrayList<Shortage>();
    for (var day : days) {
      if (day.shortage() <= 0) {
        continue;
      }
      var deadline = orderDeadline(day.date(), leadTimeDays);
      var inTime = isInTime(today, deadline);
      var orders =
          inTime
              ? List.<String>of()
              : ordersByDate.getOrDefault(day.date(), List.of()).stream().sorted().toList();
      found.add(new Shortage(itemCode, day.date(), day.shortage(), deadline, inTime, orders));
    }
    return List.copyOf(found);
  }

  /** 不足の日から、発注のリードタイムを引いた日。 */
  public static LocalDate orderDeadline(LocalDate shortageDate, int leadTimeDays) {
    return shortageDate.minusDays(leadTimeDays);
  }

  /** 今日が最終日以前なら、発注して間に合う。 */
  public static boolean isInTime(LocalDate today, LocalDate orderDeadline) {
    return !today.isAfter(orderDeadline);
  }

  /** 間に合わないものを先に、次に発注の最終日の近い順、同じ日は単品コード、日付の順にする。 */
  public static List<Shortage> ordered(List<Shortage> shortages) {
    return shortages.stream().sorted(ORDER).toList();
  }

  /** 廃棄の見込みがある日と本数を、日付の順に返す。 */
  public static List<Wasted> wasted(List<DayForecast> days) {
    return days.stream()
        .filter(day -> day.wasted() > 0)
        .map(day -> new Wasted(day.date(), day.wasted()))
        .toList();
  }
}
