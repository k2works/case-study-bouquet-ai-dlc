package com.example.bouquet.inventoryprojection.domain;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** 計算の途中で、まだ残っている入荷分。入荷日の早い順に並び、使い切った分は持たない。 */
final class UsableLots {

  private final int shelfLifeDays;
  private final List<Lot> lots = new ArrayList<>();
  private long shortage;

  /** 計算の初めからある入荷分を受け取る。 */
  UsableLots(int shelfLifeDays, List<Lot> initial) {
    this.shelfLifeDays = shelfLifeDays;
    initial.stream().sorted(Comparator.comparing(Lot::arrivedOn)).forEach(this::add);
  }

  /** その日にはもう使えない分を除き、除いた本数を返す（BR14.3）。 */
  long discardUnusableOn(LocalDate date) {
    List<Lot> unusable =
        lots.stream().filter(lot -> lot.lastUsableDate(shelfLifeDays).isBefore(date)).toList();
    lots.removeAll(unusable);
    return total(unusable);
  }

  /** 入荷した分を足す。日を進めながら足すので、いつも一番新しい分になる。 */
  void add(Lot lot) {
    if (lot.quantity() > 0) {
      lots.add(lot);
    }
  }

  /** 前の日までの不足と合わせて、入荷日の早い分から引く。足りない分は不足として持ち越す（BR14.4、BR14.5）。 */
  void ship(long quantity) {
    long rest = shortage + quantity;
    while (rest > 0 && !lots.isEmpty()) {
      Lot oldest = lots.removeFirst();
      long shipped = Math.min(rest, oldest.quantity());
      rest -= shipped;
      if (oldest.quantity() > shipped) {
        lots.addFirst(new Lot(oldest.arrivedOn(), oldest.quantity() - shipped));
      }
    }
    shortage = rest;
  }

  /** いま残っている分を、内訳の「現在の在庫」として書き留める（BR15.4）。 */
  List<RemainingLot> remaining() {
    return lots.stream().map(lot -> RemainingLot.inStock(lot, shelfLifeDays)).toList();
  }

  /** 引ききれずに持ち越している本数。 */
  long shortage() {
    return shortage;
  }

  /** 残りの合計。 */
  long total() {
    return total(lots);
  }

  private static long total(List<Lot> lots) {
    return lots.stream().mapToLong(Lot::quantity).sum();
  }
}
