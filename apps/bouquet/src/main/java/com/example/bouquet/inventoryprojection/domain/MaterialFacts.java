package com.example.bouquet.inventoryprojection.domain;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * 1 つの花材の見込みを計算するもと（RD17）。
 *
 * @param shelfLifeDays 品質維持日数
 * @param stock 入力してある在庫。未入力なら空
 * @param arrivals まだ「入荷した」を押していない入荷予定
 * @param demand 出荷日ごとの出庫予定。出庫のない日は入れない
 */
public record MaterialFacts(
    int shelfLifeDays,
    Optional<EnteredStock> stock,
    List<Lot> arrivals,
    Map<LocalDate, Long> demand) {

  /** 期間の見込みを計算する。 */
  public MaterialForecast forecast(Period period) {
    return stock
        .map(entered -> new DayByDay(this, entered, period).forecast())
        .orElseGet(() -> withoutStock(period));
  }

  /** 在庫が未入力なら、出庫予定と確認待ちだけを返す（BR15.6）。 */
  private MaterialForecast withoutStock(Period period) {
    List<DayForecast> days =
        period.dates().map(date -> DayForecast.demandOnly(date, demandOn(date))).toList();
    return new MaterialForecast(
        days, OptionalLong.empty(), unconfirmed(period.today()), false, List.of());
  }

  long demandOn(LocalDate date) {
    return demand.getOrDefault(date, 0L);
  }

  /** 期間に届く入荷予定。同じ日は 1 つに合わせる（BR14.2）。 */
  SortedMap<LocalDate, Long> arrivalsIn(Period period) {
    return arrivals.stream()
        .filter(lot -> period.contains(lot.arrivedOn()))
        .collect(Collectors.toMap(Lot::arrivedOn, Lot::quantity, Long::sum, TreeMap::new));
  }

  /** 入荷の確認待ち。日の早い順で、同じ日は足した順。見込みには足さない（BR15.2）。 */
  List<Lot> unconfirmed(LocalDate today) {
    return arrivals.stream()
        .filter(lot -> lot.arrivedOn().isBefore(today) && lot.quantity() > 0)
        .sorted(Comparator.comparing(Lot::arrivedOn))
        .toList();
  }
}
