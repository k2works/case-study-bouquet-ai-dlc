package bouquet.stockplanning.calculation;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;

/**
 * 出荷日を受けられるかの判定（K7、BR30.2、BR31.7）。保存を知らない。Java の標準だけに頼る。
 *
 * <p>変える前と後の不足を比べ、生じた不足と増えた不足のすべての日が「今日 + その単品の発注リードタイム」以降なら受ける。 1
 * 日でも前なら受けない。不足が生じても、その日までに発注が間に合うなら受ける。
 */
public final class ShipJudgement {
  private ShipJudgement() {}

  /**
   * 受けられない原因の不足。
   *
   * @param earliestArrival 今から発注して、最短で入荷できる日（今日 + 発注リードタイム）
   */
  public record Blocker(String itemCode, LocalDate date, int quantity, LocalDate earliestArrival) {}

  /** 判定。受けられないときだけ blockers が入る。 */
  public record Judgement(boolean acceptable, List<Blocker> blockers) {
    public static final Judgement ACCEPTABLE = new Judgement(true, List.of());
  }

  /**
   * 変える前と後の不足から、受けられるかを決める。
   *
   * @param today 今日（日本時間の日付）
   * @param before 変える前の不足
   * @param after 変えた後の不足
   */
  public static Judgement judge(LocalDate today, List<Shortage> before, List<Shortage> after) {
    var existing = new HashMap<String, Integer>();
    for (var shortage : before) {
      existing.merge(keyOf(shortage), shortage.quantity(), Integer::sum);
    }
    var blockers =
        after.stream()
            .filter(shortage -> shortage.quantity() > existing.getOrDefault(keyOf(shortage), 0))
            .filter(shortage -> shortage.date().isBefore(earliestArrival(today, shortage)))
            .map(shortage ->
                new Blocker(
                    shortage.itemCode(),
                    shortage.date(),
                    shortage.quantity(),
                    earliestArrival(today, shortage)))
            .sorted(Comparator.comparing(Blocker::itemCode).thenComparing(Blocker::date))
            .toList();
    return blockers.isEmpty() ? Judgement.ACCEPTABLE : new Judgement(false, blockers);
  }

  /** 今日 + 発注リードタイム。リードタイムは、不足の日と発注の最終日の差から決まる。 */
  private static LocalDate earliestArrival(LocalDate today, Shortage shortage) {
    var leadTime = ChronoUnit.DAYS.between(shortage.orderDeadline(), shortage.date());
    return today.plusDays(leadTime);
  }

  private static String keyOf(Shortage shortage) {
    return shortage.itemCode() + "|" + shortage.date();
  }
}
