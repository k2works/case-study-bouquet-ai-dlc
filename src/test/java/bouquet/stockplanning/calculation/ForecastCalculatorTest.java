package bouquet.stockplanning.calculation;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.stockplanning.calculation.DayForecast.Remaining;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u1")
@DisplayName("日別の在庫予定の計算（US3.2、BR5）")
class ForecastCalculatorTest {
  private static final LocalDate TODAY = april(1);

  /** もとの資料の表（BA001、品質維持可能日数 3）から書き写した値。 */
  private static final List<DayForecast> SOURCE_TABLE =
      List.of(
          day(1, 300, 50, List.of(left(0, 130), left(1, 300)), 0, 0),
          day(2, 200, 80, List.of(left(0, 50), left(1, 300), left(2, 200)), 0, 0),
          day(3, 200, 20, List.of(left(1, 300), left(2, 200), left(3, 200)), 30, 0),
          day(4, 0, 400, List.of(left(2, 100), left(3, 200)), 0, 0),
          day(5, 0, 170, List.of(left(3, 130)), 0, 0),
          day(6, 100, 40, List.of(left(6, 100)), 90, 0));

  private static final List<Lot> SOURCE_LOTS = List.of(new Lot("L0", april(0), april(3), 180));
  private static final List<Arrival> SOURCE_ARRIVALS =
      List.of(arrival(1, 300), arrival(2, 200), arrival(3, 200), arrival(6, 100));
  private static final List<Use> SOURCE_USES =
      List.of(use(1, 50), use(2, 80), use(3, 20), use(4, 400), use(5, 170), use(6, 40));

  @Test
  @DisplayName("もとの資料の在庫予定表と、6 日分のすべての数が一致する（AC3.2.1）")
  void matchesSourceTable() {
    assertThat(calculate(6, 3, SOURCE_LOTS, SOURCE_ARRIVALS, SOURCE_USES))
        .containsExactlyElementsOf(SOURCE_TABLE);
  }

  @Test
  @DisplayName("先の日から頼んでも、それより前の入荷と使用を計算してから返す")
  void startsCountingFromToday() {
    var result =
        ForecastCalculator.calculate(
            TODAY, april(3), 2, 3, SOURCE_LOTS, SOURCE_ARRIVALS, SOURCE_USES);

    assertThat(result).containsExactlyElementsOf(SOURCE_TABLE.subList(2, 4));
  }

  @Test
  @DisplayName("使用が多い日が続いても、不足はその日の分だけで、次の日に持ち越さない")
  void neverCarriesShortage() {
    var result =
        calculate(
            2,
            3,
            List.of(),
            List.of(arrival(1, 30), arrival(2, 30)),
            List.of(use(1, 50), use(2, 50)));

    assertThat(result).extracting(DayForecast::shortage).containsExactly(20, 20);
  }

  @Test
  @DisplayName("日数 0 の単品は、入荷した日だけ使え、残りはその日の廃棄になる")
  void wastesOnArrivalDayWithoutShelfLife() {
    var result = calculate(2, 0, List.of(), List.of(arrival(1, 10)), List.of(use(1, 4)));

    assertThat(result)
        .containsExactly(day(1, 10, 4, List.of(), 6, 0), day(2, 0, 0, List.of(), 0, 0));
  }

  @Test
  @DisplayName("期限を過ぎた入荷分は、記録のない本数だけに数え、使用にも残りにも入れない")
  void separatesExpiredLots() {
    var lots =
        List.of(
            new Lot("OLD", TODAY.minusDays(5), TODAY.minusDays(1), 20),
            new Lot("TODAY", TODAY.minusDays(3), TODAY, 5));

    assertThat(ForecastCalculator.expiredUnrecorded(TODAY, lots)).isEqualTo(20);
    assertThat(calculate(1, 3, lots, List.of(), List.of(use(1, 8))))
        .containsExactly(day(1, 0, 8, List.of(), 0, 3));
  }

  @Test
  @DisplayName("昨日までの使用予定と入荷予定は、計算に入れない")
  void ignoresPastPlans() {
    var result = calculate(1, 3, List.of(), List.of(arrival(0, 100)), List.of(use(0, 30)));

    assertThat(result).containsExactly(day(1, 0, 0, List.of(), 0, 0));
  }

  @Test
  @DisplayName("使用予定がなくなると、使用が減り、期限まで残りが増える")
  void restoresStockWhenUseIsRemoved() {
    var lots = List.of(new Lot("L1", april(1), april(2), 100));

    assertThat(calculate(2, 3, lots, List.of(), List.of(use(1, 30))))
        .extracting(DayForecast::wasted)
        .containsExactly(0, 70);
    assertThat(calculate(2, 3, lots, List.of(), List.of()))
        .containsExactly(
            day(1, 0, 0, List.of(left(1, 100)), 0, 0), day(2, 0, 0, List.of(), 100, 0));
  }

  @Test
  @DisplayName("日数を 3 から 5 に変えると、入荷済みの分の廃棄の日は変わらず、入荷予定の分だけが延びる")
  void appliesNewShelfLifeToPlannedArrivalsOnly() {
    var lots = List.of(new Lot("L1", april(1), april(4), 10));
    var arrivals = List.of(arrival(2, 20));

    assertThat(wastedDays(calculate(10, 3, lots, arrivals, List.of())))
        .containsExactly("4/4: 10", "4/5: 20");
    assertThat(wastedDays(calculate(10, 5, lots, arrivals, List.of())))
        .containsExactly("4/4: 10", "4/7: 20");
  }

  @Test
  @DisplayName("在庫も予定もなければ、どの日も 0 で返す")
  void returnsZerosWithoutData() {
    assertThat(calculate(90, 3, List.of(), List.of(), List.of()))
        .hasSize(90)
        .allSatisfy(day -> {
          assertThat(day.arrivals() + day.uses() + day.wasted() + day.shortage()).isZero();
          assertThat(day.lots()).isEmpty();
        });
  }

  @Test
  @DisplayName("同じ日の入荷分は、期限の早い順、次に番号の順に使い、残りは入荷日ごとにまとめる")
  void usesEarlierExpiryFirst() {
    var lots =
        new ArrayList<>(
            List.of(
                new Lot("C", april(0), april(5), 10),
                new Lot("B", april(0), april(1), 10),
                new Lot("A", april(0), april(5), 10)));

    assertThat(calculate(1, 3, lots, List.of(), List.of(use(1, 12))))
        .containsExactly(day(1, 0, 12, List.of(left(0, 18)), 0, 0));
  }

  private static List<DayForecast> calculate(
      int days, int shelfLife, List<Lot> lots, List<Arrival> arrivals, List<Use> uses) {
    return ForecastCalculator.calculate(TODAY, TODAY, days, shelfLife, lots, arrivals, uses);
  }

  private static List<String> wastedDays(List<DayForecast> days) {
    return days.stream()
        .filter(day -> day.wasted() > 0)
        .map(day -> "4/" + day.date().getDayOfMonth() + ": " + day.wasted())
        .toList();
  }

  private static DayForecast day(
      int day, int arrivals, int uses, List<Remaining> lots, int wasted, int shortage) {
    return new DayForecast(april(day), arrivals, uses, lots, wasted, shortage);
  }

  private static Remaining left(int arrivalDay, int quantity) {
    return new Remaining(april(arrivalDay), quantity);
  }

  private static Arrival arrival(int day, int quantity) {
    return new Arrival("P" + day, april(day), quantity);
  }

  private static Use use(int day, int quantity) {
    return new Use(april(day), quantity);
  }

  /** 4 月の日付。0 は 3 月 31 日。 */
  private static LocalDate april(int day) {
    return LocalDate.of(2026, 3, 31).plusDays(day);
  }
}
