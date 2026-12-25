package com.example.bouquet.inventoryprojection.domain;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * 入力してある在庫。見込みの計算の始まりになる。
 *
 * @param countedAt 在庫を入力した日時
 * @param lots 入荷分。入力したあとに「入荷した」で足した分も含む
 */
public record EnteredStock(OffsetDateTime countedAt, List<Lot> lots) {

  /** 入荷分を、あとから変えられない並びにする。 */
  public EnteredStock {
    lots = List.copyOf(lots);
  }

  /** 在庫を入力した日。 */
  public LocalDate countedOn() {
    return countedAt.toLocalDate();
  }

  /** 入力した日にもうあった入荷分。計算の初めから使える（BR14.2）。 */
  List<Lot> countedLots() {
    return lots.stream().filter(lot -> !lot.arrivedOn().isAfter(countedOn())).toList();
  }

  /** 入力した日のあと、その日に「入荷した」で足した入荷分。 */
  List<Lot> lotsReceivedOn(LocalDate date) {
    return lots.stream()
        .filter(lot -> date.isAfter(countedOn()) && lot.arrivedOn().equals(date))
        .toList();
  }
}
