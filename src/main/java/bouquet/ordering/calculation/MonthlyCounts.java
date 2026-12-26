package bouquet.ordering.calculation;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 出荷できずの月ごとの件数の並べ方（BR42.3）。0 件の月も補い、新しい月を先にする。保存を知らない。 */
public final class MonthlyCounts {
  private MonthlyCounts() {}

  /** from から to までの月を、新しい順に並べる。数えていない月は 0 件。 */
  public static List<MonthCount> fill(
      YearMonth from, YearMonth to, Map<YearMonth, Integer> counts) {
    var rows = new ArrayList<MonthCount>();
    for (var month = to; !month.isBefore(from); month = month.minusMonths(1)) {
      rows.add(new MonthCount(month, counts.getOrDefault(month, 0)));
    }
    return List.copyOf(rows);
  }

  /** 月の最初の日。 */
  public static LocalDate firstDay(YearMonth month) {
    return month.atDay(1);
  }

  /** 次の月の最初の日（その月を含まない上の端）。 */
  public static LocalDate nextMonthFirstDay(YearMonth month) {
    return month.plusMonths(1).atDay(1);
  }
}
