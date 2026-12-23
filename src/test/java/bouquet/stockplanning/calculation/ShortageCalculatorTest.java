package bouquet.stockplanning.calculation;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u3")
@DisplayName("不足、発注の最終日、間に合うか、廃棄の見込み、期限切れ（BR17.1 から BR17.3、BR19.2、BR13.3）")
class ShortageCalculatorTest {
  private static final LocalDate TODAY = LocalDate.of(2026, 4, 1);

  private static LocalDate date(int month, int day) {
    return LocalDate.of(2026, month, day);
  }

  private static LocalDate april(int day) {
    return date(4, day);
  }

  private static DayForecast day(int day, int shortage, int wasted) {
    return new DayForecast(april(day), 0, 0, List.of(), wasted, shortage);
  }

  private static Shortage shortage(
      String item, LocalDate date, LocalDate deadline, boolean inTime) {
    return new Shortage(item, date, 1, deadline, inTime, List.of());
  }

  @Test
  @DisplayName("発注の最終日は、不足の日からリードタイムを引いた日（リードタイム 0 日なら不足の日そのもの）")
  void subtractsLeadTime() {
    assertThat(ShortageCalculator.orderDeadline(april(10), 2)).isEqualTo(april(8));
    assertThat(ShortageCalculator.orderDeadline(april(10), 0)).isEqualTo(april(10));
    assertThat(ShortageCalculator.orderDeadline(april(1), 3)).isEqualTo(date(3, 29));
  }

  @Test
  @DisplayName("今日が最終日ちょうどなら間に合い、最終日の翌日なら間に合わない（リードタイムちょうど）")
  void judgesInTimeAtBoundary() {
    assertThat(ShortageCalculator.isInTime(TODAY, april(2))).isTrue();
    assertThat(ShortageCalculator.isInTime(TODAY, april(1))).isTrue();
    assertThat(ShortageCalculator.isInTime(TODAY, date(3, 31))).isFalse();
  }

  @Test
  @DisplayName("不足のない日は返さず、不足のある日だけを、日付の順に、本数と最終日つきで返す")
  void listsOnlyShortageDays() {
    var days = List.of(day(1, 0, 0), day(2, 5, 0), day(3, 0, 0), day(4, 12, 0));

    var found = ShortageCalculator.shortages("BA001", TODAY, 2, days, Map.of());

    assertThat(found)
        .containsExactly(
            new Shortage("BA001", april(2), 5, date(3, 31), false, List.of()),
            new Shortage("BA001", april(4), 12, april(2), true, List.of()));
  }

  @Test
  @DisplayName("間に合わない不足にだけ、その日に使う受注の番号を、注文番号の順に付ける")
  void attachesOrdersToLateShortagesOnly() {
    var days = List.of(day(2, 5, 0), day(4, 12, 0));
    var orders =
        Map.of(
            april(2), List.of("J-2", "J-1"),
            april(4), List.of("J-3"));

    var found = ShortageCalculator.shortages("BA001", TODAY, 2, days, orders);

    assertThat(found.get(0).affectedOrders()).containsExactly("J-1", "J-2");
    assertThat(found.get(0).inTime()).isFalse();
    assertThat(found.get(1).affectedOrders()).isEmpty();
  }

  @Test
  @DisplayName("間に合わない不足に受注がなければ、空の一覧とする。不足が 0 本の予定なら何も返さない")
  void handlesNoOrdersAndNoShortage() {
    assertThat(
            ShortageCalculator.shortages("BA001", TODAY, 5, List.of(day(2, 1, 0)), Map.of())
                .getFirst()
                .affectedOrders())
        .isEmpty();
    assertThat(ShortageCalculator.shortages("BA001", TODAY, 5, List.of(day(2, 0, 3)), Map.of()))
        .isEmpty();
    assertThat(ShortageCalculator.shortages("BA001", TODAY, 5, List.of(), Map.of())).isEmpty();
  }

  @Test
  @DisplayName("並べ方は、間に合わないものを先に、次に最終日の近い順、同じ日は単品コード、日付の順")
  void ordersLateFirstThenDeadline() {
    var lateB = shortage("B", april(3), date(3, 30), false);
    var lateA = shortage("A", april(5), date(3, 30), false);
    var lateEarlier = shortage("Z", april(4), date(3, 29), false);
    var soonB = shortage("B", april(6), april(2), true);
    var soonA2 = shortage("A", april(7), april(2), true);
    var soonA1 = shortage("A", april(6), april(2), true);
    var later = shortage("A", april(9), april(5), true);

    var ordered =
        ShortageCalculator.ordered(
            List.of(later, soonB, lateB, soonA2, soonA1, lateA, lateEarlier));

    assertThat(ordered).containsExactly(lateEarlier, lateA, lateB, soonA1, soonA2, soonB, later);
  }

  @Test
  @DisplayName("廃棄の見込みは、その日が期限で残りのある日だけを、日付の順に返す")
  void listsWasteOnDaysWithRemaining() {
    var days = List.of(day(1, 0, 0), day(2, 0, 30), day(3, 4, 0), day(4, 0, 1));

    assertThat(ShortageCalculator.wasted(days))
        .containsExactly(new Wasted(april(2), 30), new Wasted(april(4), 1));
    assertThat(ShortageCalculator.wasted(List.of())).isEmpty();
  }

  @Test
  @DisplayName("期限切れの本数は、期限の前日までのものを数え、期限の当日のものは数えない")
  void countsExpiredBeforeTodayOnly() {
    var yesterday = new Lot("L1", date(3, 28), date(3, 31), 7);
    var dueToday = new Lot("L2", date(3, 29), april(1), 5);
    var tomorrow = new Lot("L3", date(3, 30), april(2), 9);

    assertThat(ForecastCalculator.expiredUnrecorded(TODAY, List.of(yesterday, dueToday, tomorrow)))
        .isEqualTo(7);
    assertThat(ForecastCalculator.expiredUnrecorded(TODAY, List.of(dueToday, tomorrow))).isZero();
  }
}
