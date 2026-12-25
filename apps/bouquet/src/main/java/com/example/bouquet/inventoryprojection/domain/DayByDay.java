package com.example.bouquet.inventoryprojection.domain;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.OptionalLong;
import java.util.SortedMap;
import java.util.stream.Stream;

/** 在庫を入力した日から示す最後の日まで、1 日ずつ進める計算（BR14.1、RD17）。 */
final class DayByDay {

  private final MaterialFacts facts;
  private final EnteredStock stock;
  private final Period period;
  private final SortedMap<LocalDate, Long> planned;
  private final UsableLots usable;
  private final List<DayForecast> days = new ArrayList<>();
  private List<RemainingLot> remaining = List.of();
  private long expired;

  DayByDay(MaterialFacts facts, EnteredStock stock, Period period) {
    this.facts = facts;
    this.stock = stock;
    this.period = period;
    this.planned = facts.arrivalsIn(period);
    this.usable = new UsableLots(facts.shelfLifeDays(), stock.countedLots());
  }

  MaterialForecast forecast() {
    // PC の時計を戻したときは、入力した日が先の日になることがある。示すのは、いつも今日から
    LocalDate start =
        stock.countedOn().isBefore(period.today()) ? stock.countedOn() : period.today();
    start.datesUntil(period.lastDate().plusDays(1)).forEach(this::pass);
    return new MaterialForecast(
        List.copyOf(days),
        OptionalLong.of(expired),
        facts.unconfirmed(period.today()),
        !stock.countedOn().equals(period.today()),
        lots());
  }

  /** 1 日を、廃棄、入荷、出庫の順に進める。「入荷した」で足した分は、その日に捨てることがないので、書き留める前に足す。 */
  private void pass(LocalDate date) {
    stock.lotsReceivedOn(date).forEach(usable::add);
    if (date.equals(period.today())) {
      remaining = usable.remaining();
    }
    // 入力した日の前の日までは、入力した本数のままにし、廃棄も出庫も引かない
    boolean counted = !date.isBefore(stock.countedOn());
    long discard = counted ? usable.discardUnusableOn(date) : 0;
    long arrival = planned.getOrDefault(date, 0L);
    usable.add(new Lot(date, arrival));
    usable.ship(counted ? facts.demandOn(date) : 0);
    if (date.isBefore(period.today())) {
      expired += discard;
    } else {
      record(date, arrival, discard);
    }
  }

  private void record(LocalDate date, long arrival, long discard) {
    days.add(
        new DayForecast(
            date,
            facts.demandOn(date),
            OptionalLong.of(arrival),
            OptionalLong.of(discard),
            OptionalLong.of(usable.total()),
            OptionalLong.of(usable.shortage())));
  }

  /** 内訳の入荷分。並べ替えは順番を崩さないので、同じ日は現在の在庫が先になる。 */
  private List<RemainingLot> lots() {
    Stream<RemainingLot> arriving =
        planned.entrySet().stream()
            .map(entry -> new Lot(entry.getKey(), entry.getValue()))
            .filter(lot -> lot.quantity() > 0)
            .map(lot -> RemainingLot.planned(lot, facts.shelfLifeDays()));
    return Stream.concat(remaining.stream(), arriving)
        .sorted(Comparator.comparing(RemainingLot::arrivedOn))
        .toList();
  }
}
