package com.example.bouquet.inventory.domain;

import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * 1 つの花材の、入荷予定。在庫とは別に、自分の版の番号を持つ（BR12.1）。
 *
 * @param materialId 花材の番号
 * @param arrivals 予定の行。日の早い順。同じ日は、足した順
 * @param changedAt 最後に変えた日時
 * @param version 版の番号
 */
public record ArrivalPlan(
    String materialId, List<PlannedArrival> arrivals, OffsetDateTime changedAt, int version) {

  /** 日の早い順に並べる。同じ日の行は、渡された順のままにする。 */
  public ArrivalPlan {
    arrivals = arrivals.stream().sorted(Comparator.comparing(PlannedArrival::expectedOn)).toList();
  }

  /** 番号の合う行を探す。 */
  public Optional<PlannedArrival> find(String arrivalId) {
    return arrivals.stream().filter(row -> row.arrivalId().equals(arrivalId)).findFirst();
  }

  /** 届いた予定を、本数にかかわらず全部消した、次の版（BR11.1）。 */
  public ArrivalPlan without(String arrivalId, OffsetDateTime now) {
    List<PlannedArrival> rest =
        arrivals.stream().filter(row -> !row.arrivalId().equals(arrivalId)).toList();
    return new ArrivalPlan(materialId, rest, now, version + 1);
  }
}
