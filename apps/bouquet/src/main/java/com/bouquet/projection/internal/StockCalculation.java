package com.bouquet.projection.internal;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * 在庫推移の計算です（BR28.1〜BR28.5）。渡された値だけで結果が決まり、データベースにも時計にもほかのまとまりにも触れません（ADR-001）。
 *
 * <p>手持ちを「使える最後の日」の順に並べて持ち、日ごとに 1 回だけ進めます。
 */
final class StockCalculation {

  /** 表に出す日数です。 */
  static final int SHOWN_DAYS = 14;

  private final TreeMap<LocalDate, Integer> hand = new TreeMap<>();
  private final Map<LocalDate, Integer> arriving = new HashMap<>();
  private final Map<LocalDate, Integer> leaving = new HashMap<>();
  private final Map<LocalDate, LocalDate> arrivingUsableUntil = new HashMap<>();
  private int debt;
  private int balance;

  private StockCalculation() {}

  static Projection project(ProjectionInput input) {
    if (input.countedOn() == null || input.countedOn().isAfter(input.today())) {
      return Projection.empty();
    }
    return new StockCalculation().run(input);
  }

  private Projection run(ProjectionInput input) {
    LocalDate last = input.today().plusDays(SHOWN_DAYS - 1L);
    input.lots().forEach(lot -> keep(lot.quantity(), lot.usableUntil()));
    balance = input.lots().stream().mapToInt(ProjectionInput.Lot::quantity).sum();
    input
        .outbound()
        .forEach(row -> leaving.merge(row.shippingDate(), row.quantity(), Integer::sum));
    input.arrivals().forEach(this::arrive);
    int expired = discardBefore(input.countedOn());
    int opening = 0;
    List<ProjectionDay> shown = new ArrayList<>();
    int scanned = 0;
    for (LocalDate date = input.countedOn(); !date.isAfter(last); date = date.plusDays(1)) {
      if (date.equals(input.today())) {
        opening = balance;
      }
      ProjectionDay day = advance(date, date.equals(input.countedOn()) ? expired : 0);
      scanned++;
      if (!date.isBefore(input.today())) {
        shown.add(day);
      }
    }
    return new Projection(opening, shown, scanned);
  }

  /** 1 日分を進めます。入荷を足し、不足と出庫を手持ちから引き、使える最後の日の残りを廃棄にします。 */
  private ProjectionDay advance(LocalDate date, int expiredAtCount) {
    int inbound = arriving.getOrDefault(date, 0);
    int outbound = leaving.getOrDefault(date, 0);
    if (inbound > 0) {
      keep(inbound, arrivingUsableUntil.get(date));
    }
    debt = take(debt + outbound);
    int waste = expiredAtCount + discardThrough(date);
    balance = balance + inbound - outbound - waste;
    return new ProjectionDay(date, inbound, outbound, waste, balance, Math.max(0, -balance));
  }

  private void arrive(ProjectionInput.Arrival arrival) {
    arriving.merge(arrival.arrivesOn(), arrival.quantity(), Integer::sum);
    arrivingUsableUntil.merge(arrival.arrivesOn(), arrival.usableUntil(), StockCalculation::later);
  }

  private static LocalDate later(LocalDate first, LocalDate second) {
    return first.isAfter(second) ? first : second;
  }

  private void keep(int quantity, LocalDate usableUntil) {
    if (quantity > 0) {
      hand.merge(usableUntil, quantity, Integer::sum);
    }
  }

  /** 使える最後の日が近い手持ちから引き、引ききれなかった数量を返します。 */
  private int take(int wanted) {
    int remaining = wanted;
    while (remaining > 0 && !hand.isEmpty()) {
      Map.Entry<LocalDate, Integer> nearest = hand.firstEntry();
      int taken = Math.min(remaining, nearest.getValue());
      remaining -= taken;
      if (taken == nearest.getValue()) {
        hand.pollFirstEntry();
      } else {
        hand.put(nearest.getKey(), nearest.getValue() - taken);
      }
    }
    return remaining;
  }

  /** 数えた日より前に使える最後の日を過ぎていた行を、手持ちから外して数量を返します（BR28.4）。 */
  private int discardBefore(LocalDate date) {
    var expired = hand.headMap(date);
    int quantity = expired.values().stream().mapToInt(Integer::intValue).sum();
    expired.clear();
    return quantity;
  }

  /** その日が使える最後の日の手持ちの残りを外して、数量を返します（BR28.4）。 */
  private int discardThrough(LocalDate date) {
    var due = hand.headMap(date, true);
    int quantity = due.values().stream().mapToInt(Integer::intValue).sum();
    due.clear();
    return quantity;
  }
}
