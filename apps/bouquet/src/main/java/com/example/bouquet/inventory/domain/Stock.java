package com.example.bouquet.inventory.domain;

import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * 1 つの花材の、現在の在庫。記録がないことは「在庫が未入力」を表す（BR6.4）。
 *
 * @param materialId 花材の番号
 * @param lots 入荷分。入荷日の早い順。1 つもなければ 0 本
 * @param countedAt 在庫を入力した日時
 * @param changedAt 最後に変えた日時
 * @param version 版の番号
 */
public record Stock(
    String materialId,
    List<Lot> lots,
    OffsetDateTime countedAt,
    OffsetDateTime changedAt,
    int version) {

  /** 入荷分を、入荷日の早い順に並べる。 */
  public Stock {
    lots = lots.stream().sorted(Comparator.comparing(Lot::arrivedOn)).toList();
  }

  /**
   * 届いた入荷分を足した、次の版。同じ入荷日の入荷分があれば、その本数に足す。在庫を入力した日時は変えない（BR11.1、BR11.2）。
   *
   * @return 足した本数が、扱える上限を超えるなら空
   */
  public Optional<Stock> receive(Lot arrived, OffsetDateTime now) {
    long sameDay =
        lots.stream()
            .filter(lot -> lot.arrivedOn().equals(arrived.arrivedOn()))
            .mapToLong(Lot::quantity)
            .sum();
    long quantity = sameDay + arrived.quantity();
    if (quantity > Integer.MAX_VALUE) {
      return Optional.empty();
    }
    List<Lot> next =
        Stream.concat(
                lots.stream().filter(lot -> !lot.arrivedOn().equals(arrived.arrivedOn())),
                Stream.of(new Lot(arrived.arrivedOn(), (int) quantity)))
            .toList();
    return Optional.of(new Stock(materialId, next, countedAt, now, version + 1));
  }
}
