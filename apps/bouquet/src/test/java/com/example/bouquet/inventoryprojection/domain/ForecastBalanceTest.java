package com.example.bouquet.inventoryprojection.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Random;
import java.util.function.ToLongFunction;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** 決めた種から作る 1,000 通りのデータで、本数の出入りが合うことを確かめる（NFR3.11）。 */
@Tag("u6")
@DisplayName("見込みの計算の、本数の出入り")
class ForecastBalanceTest {

  private static final long SEED = 20_261_220L;
  private static final int CASES = 1_000;
  private static final int CASES_COUNTED_LONG_AGO = 20;
  private static final LocalDate TODAY = LocalDate.parse("2026-12-20");

  /** どの境目も、必ず何通りかに入っていることを数える。 */
  private enum Boundary {
    LAST_USABLE_TODAY,
    UNUSABLE_FROM_TODAY,
    STOCK_ARRIVED_TODAY,
    PLANNED_TODAY,
    UNCONFIRMED,
    SAME_DAY_ARRIVALS,
    ZERO_QUANTITY,
    DEMAND_BEFORE_COUNT,
    COUNTED_TODAY,
    COUNTED_365_DAYS_AGO,
    EXPIRED,
    SHORTAGE_BEFORE_TODAY
  }

  @Test
  @DisplayName("1,000 通りのどのデータでも、4 つの式が成り立ち、決めた境目がどれも入っている")
  void balancesInEveryCase() {
    Map<Boundary, Integer> found = new EnumMap<>(Boundary.class);
    for (int number = 0; number < CASES; number++) {
      MaterialFacts facts = facts(number);
      assertThatNoException()
          .as("種 %d の %d 番目：%s", SEED, number, facts)
          .isThrownBy(() -> assertBalanced(facts));
      for (Boundary boundary : boundaries(facts)) {
        found.merge(boundary, 1, Integer::sum);
      }
    }

    assertThat(found).containsOnlyKeys(Boundary.values());
    assertThat(found).containsEntry(Boundary.COUNTED_365_DAYS_AGO, CASES_COUNTED_LONG_AGO);
  }

  private static void assertBalanced(MaterialFacts facts) {
    MaterialForecast month = facts.forecast(new Period(TODAY, 30));
    MaterialForecast week = facts.forecast(new Period(TODAY, 7));

    for (MaterialForecast forecast : List.of(week, month)) {
      assertNothingLost(facts, forecast);
      assertTodayFromStock(facts, forecast);
      assertThat(forecast.days())
          .as("見込みと不足の少なくとも一方は 0")
          .allMatch(day -> value(day.available()) == 0 || value(day.shortage()) == 0);
    }
    assertThat(week.days()).as("7 日間は、30 日間の初めの 7 日と同じ").isEqualTo(month.days().subList(0, 7));
  }

  /** 式 1。入った本数と、出ていった本数と残りの合計が同じ。入った本数と出庫予定は、作ったデータから求める。 */
  private static void assertNothingLost(MaterialFacts facts, MaterialForecast forecast) {
    EnteredStock stock = facts.stock().orElseThrow();
    DayForecast last = forecast.days().getLast();
    long entered = sum(stock.lots(), Lot::quantity);
    long planned =
        facts.arrivals().stream()
            .filter(
                lot -> !lot.arrivedOn().isBefore(TODAY) && !lot.arrivedOn().isAfter(last.date()))
            .mapToLong(Lot::quantity)
            .sum();
    long shipped = demandBetween(facts, stock.countedOn(), last.date()) - value(last.shortage());
    long discarded = sum(forecast.days(), day -> value(day.discard()));

    assertThat(shipped + discarded + value(forecast.expired()) + value(last.available()))
        .as("式 1：出庫 %d、廃棄 %d、期限切れ、最後の日の見込みの合計", shipped, discarded)
        .isEqualTo(entered + planned);
  }

  /** 式 3。今日の見込みと不足は、内訳の「現在の在庫」から求めたものと同じ。 */
  private static void assertTodayFromStock(MaterialFacts facts, MaterialForecast forecast) {
    DayForecast today = forecast.days().getFirst();
    long remaining = sum(forecast.lots(), lot -> lot.planned() ? 0 : lot.quantity());

    assertThat(value(today.available()) - value(today.shortage()))
        .as("式 3：今日の見込み − 今日の不足")
        .isEqualTo(
            remaining
                - value(today.discard())
                + value(today.arrival())
                - today.demand()
                - shortageBeforeToday(facts));
  }

  /** 昨日までの不足。昨日を今日として計算し直して求める。今日入力したなら 0。 */
  private static long shortageBeforeToday(MaterialFacts facts) {
    EnteredStock stock = facts.stock().orElseThrow();
    if (stock.countedOn().equals(TODAY)) {
      return 0;
    }
    // 昨日から見た入荷予定には、今は確認待ちのものが入るので、除いて計算する
    MaterialFacts known =
        new MaterialFacts(facts.shelfLifeDays(), facts.stock(), List.of(), facts.demand());
    return value(known.forecast(new Period(TODAY.minusDays(1), 1)).days().getFirst().shortage());
  }

  private static List<Boundary> boundaries(MaterialFacts facts) {
    List<Boundary> found = new ArrayList<>();
    EnteredStock stock = facts.stock().orElseThrow();
    List<LocalDate> arrivals = facts.arrivals().stream().map(Lot::arrivedOn).toList();
    LocalDate firstShippable = TODAY.minusDays(facts.shelfLifeDays());
    Map<Boundary, Boolean> checks = new EnumMap<>(Boundary.class);
    checks.put(Boundary.LAST_USABLE_TODAY, hasLot(stock, firstShippable));
    checks.put(Boundary.UNUSABLE_FROM_TODAY, hasLot(stock, firstShippable.minusDays(1)));
    checks.put(Boundary.STOCK_ARRIVED_TODAY, hasLot(stock, TODAY));
    checks.put(Boundary.PLANNED_TODAY, arrivals.contains(TODAY));
    checks.put(Boundary.UNCONFIRMED, arrivals.stream().anyMatch(TODAY::isAfter));
    checks.put(Boundary.SAME_DAY_ARRIVALS, arrivals.stream().distinct().count() < arrivals.size());
    checks.put(Boundary.ZERO_QUANTITY, stock.lots().stream().anyMatch(lot -> lot.quantity() == 0));
    checks.put(
        Boundary.DEMAND_BEFORE_COUNT,
        demandBetween(facts, LocalDate.MIN, stock.countedOn().minusDays(1)) > 0);
    checks.put(Boundary.COUNTED_TODAY, stock.countedOn().equals(TODAY));
    checks.put(Boundary.COUNTED_365_DAYS_AGO, stock.countedOn().equals(TODAY.minusDays(365)));
    checks.put(Boundary.EXPIRED, value(facts.forecast(new Period(TODAY, 7)).expired()) > 0);
    checks.put(Boundary.SHORTAGE_BEFORE_TODAY, shortageBeforeToday(facts) > 0);
    checks.forEach((boundary, included) -> {
      if (included) {
        found.add(boundary);
      }
    });
    return found;
  }

  private static boolean hasLot(EnteredStock stock, LocalDate arrivedOn) {
    return stock.lots().stream()
        .anyMatch(lot -> lot.quantity() > 0 && lot.arrivedOn().equals(arrivedOn));
  }

  /** 1 通りごとに種を変え、失敗した 1 通りだけを作り直せるようにする。 */
  private static MaterialFacts facts(int number) {
    Random random = new Random(SEED + number);
    int countedDaysAgo = number < CASES_COUNTED_LONG_AGO ? 365 : random.nextInt(0, 41);
    LocalDate countedOn = TODAY.minusDays(countedDaysAgo);
    List<Lot> stock = lots(random, countedOn.minusDays(20), TODAY);
    List<Lot> arrivals = lots(random, TODAY.minusDays(10), TODAY.plusDays(40));
    Map<LocalDate, Long> demand = new HashMap<>();
    countedOn
        .minusDays(5)
        .datesUntil(TODAY.plusDays(36))
        .forEach(date -> demand.put(date, random.nextLong(0, 21)));
    return new MaterialFacts(
        random.nextInt(1, 15),
        Optional.of(
            new EnteredStock(countedOn.atTime(9, 0).atOffset(ZoneOffset.ofHours(9)), stock)),
        arrivals,
        demand);
  }

  /** 0 から 6 行。初めの日から終わりの日までに入荷した 0 から 50 本。 */
  private static List<Lot> lots(Random random, LocalDate first, LocalDate last) {
    return IntStream.range(0, random.nextInt(0, 7))
        .mapToObj(_ ->
            new Lot(
                LocalDate.ofEpochDay(random.nextLong(first.toEpochDay(), last.toEpochDay() + 1)),
                random.nextLong(0, 51)))
        .toList();
  }

  private static long demandBetween(MaterialFacts facts, LocalDate first, LocalDate last) {
    return facts.demand().entrySet().stream()
        .filter(day -> !day.getKey().isBefore(first) && !day.getKey().isAfter(last))
        .mapToLong(Map.Entry::getValue)
        .sum();
  }

  private static <T> long sum(List<T> items, ToLongFunction<T> quantity) {
    return items.stream().mapToLong(quantity).sum();
  }

  private static long value(OptionalLong quantity) {
    return quantity.orElseThrow();
  }
}
