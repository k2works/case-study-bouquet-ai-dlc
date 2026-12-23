package bouquet.purchasing.calculation;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** 入荷予定日と入荷した日の範囲（BR21.4、BR24.1、BR24.2、BR25.1）。今日は引数で受け、時計を使わない。 */
public final class ArrivalDates {
  private static final String EXPECTED = "expectedArrivalDate";
  private static final String RECEIVED = "receivedDate";
  private static final String QUANTITY = "receivedQuantity";

  private ArrivalDates() {}

  /** 入荷予定日の最短。今日 + 単品の発注リードタイム。 */
  public static LocalDate earliest(LocalDate today, int leadTimeDays) {
    return today.plusDays(leadTimeDays);
  }

  /** 入荷予定日の上限。今日 + 90 日で、最短がそれより後なら最短。 */
  public static LocalDate latest(LocalDate today, int leadTimeDays) {
    var limit = today.plusDays(PurchaseLimits.ARRIVAL_DAYS);
    var earliest = earliest(today, leadTimeDays);
    return earliest.isAfter(limit) ? earliest : limit;
  }

  /** 発注を記録するときの入荷予定日。 */
  public static List<Problem> checkExpected(LocalDate expected, LocalDate today, int leadTimeDays) {
    return checkBetween(expected, earliest(today, leadTimeDays), latest(today, leadTimeDays));
  }

  /**
   * 入荷予定日を変えるときの新しい日。
   *
   * @param isOverdue 未入荷なら、今日以降。入荷待ちなら、今日 + リードタイム以降
   */
  public static List<Problem> checkChange(
      LocalDate expected, LocalDate today, int leadTimeDays, boolean isOverdue) {
    var first = isOverdue ? today : earliest(today, leadTimeDays);
    return checkBetween(expected, first, latest(today, leadTimeDays));
  }

  private static List<Problem> checkBetween(LocalDate expected, LocalDate first, LocalDate last) {
    var problems = new ArrayList<Problem>();
    if (expected == null) {
      problems.add(new Problem(EXPECTED, "入荷予定日を入れてください。"));
    } else if (expected.isBefore(first)) {
      problems.add(new Problem(EXPECTED, "入荷予定日は %s以降にしてください。".formatted(text(first))));
    } else if (expected.isAfter(last)) {
      problems.add(
          new Problem(
              EXPECTED,
              "入荷予定日は %sまでにしてください。在庫予定は %d 日先まで見ます。年や月の打ち間違いがないか確かめてください。"
                  .formatted(text(last), PurchaseLimits.ARRIVAL_DAYS)));
    }
    return problems;
  }

  /** 入荷した日は、発注を記録した日以降、今日以前。 */
  public static List<Problem> checkReceived(
      LocalDate received, LocalDate orderedDate, LocalDate today) {
    var problems = new ArrayList<Problem>();
    if (received == null) {
      problems.add(new Problem(RECEIVED, "入荷した日を入れてください。"));
    } else if (received.isAfter(today)) {
      problems.add(new Problem(RECEIVED, "入荷した日は今日以前の日を入れてください。"));
    } else if (received.isBefore(orderedDate)) {
      problems.add(
          new Problem(RECEIVED, "入荷した日は発注を記録した %s以降にしてください。".formatted(text(orderedDate))));
    }
    return problems;
  }

  /** 入荷した本数は、1 以上、上限以下。 */
  public static List<Problem> checkReceivedQuantity(Integer quantity) {
    var problems = new ArrayList<Problem>();
    if (quantity == null || quantity < 1) {
      problems.add(new Problem(QUANTITY, "入荷した本数は 1 以上の整数を入れてください。"));
    } else if (quantity > PurchaseLimits.MAX_QUANTITY) {
      problems.add(
          new Problem(QUANTITY, "入荷した本数は %d 本までです。".formatted(PurchaseLimits.MAX_QUANTITY)));
    }
    return problems;
  }

  /** 4 月 3 日 */
  static String text(LocalDate date) {
    return "%d 月 %d 日".formatted(date.getMonthValue(), date.getDayOfMonth());
  }
}
