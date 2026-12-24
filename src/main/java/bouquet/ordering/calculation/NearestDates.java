package bouquet.ordering.calculation;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;

/** 選んだ日に近い、受けられる日の選び方（BR31.4）。保存を知らない。 */
public final class NearestDates {
  private NearestDates() {}

  /**
   * 選んだ日に近い順に、最大 count 日を返す。同じ近さは早い日を先にする。選んだ日そのものは含めない。
   *
   * @param acceptable 受けられる届け日
   */
  public static List<LocalDate> nearest(LocalDate chosen, List<LocalDate> acceptable, int count) {
    return acceptable.stream()
        .filter(date -> !date.equals(chosen))
        .sorted(
            Comparator.comparingLong(
                    (LocalDate date) -> Math.abs(ChronoUnit.DAYS.between(chosen, date)))
                .thenComparing(Comparator.naturalOrder()))
        .limit(count)
        .toList();
  }
}
