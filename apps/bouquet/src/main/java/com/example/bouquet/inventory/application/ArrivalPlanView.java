package com.example.bouquet.inventory.application;

import com.example.bouquet.inventory.domain.ArrivalPlan;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

/**
 * ほかの部品に見せる、1 つの花材の入荷予定（CT7）。
 *
 * @param materialId 花材の番号
 * @param arrivals 予定の行。日の早い順。同じ日は、足した順。日を過ぎたものも含む
 * @param changedAt 最後に変えた日時。まだ保存がなければ空
 * @param version 版の番号。まだ保存がなければ 0
 */
public record ArrivalPlanView(
    String materialId, List<Arrival> arrivals, Optional<OffsetDateTime> changedAt, int version) {

  /**
   * 予定の行。
   *
   * @param arrivalId 予定の番号
   * @param expectedOn 入荷する日
   * @param quantity 本数
   */
  public record Arrival(String arrivalId, LocalDate expectedOn, int quantity) {}

  static ArrivalPlanView of(ArrivalPlan plan) {
    return new ArrivalPlanView(
        plan.materialId(),
        plan.arrivals().stream()
            .map(row -> new Arrival(row.arrivalId(), row.expectedOn(), row.quantity()))
            .toList(),
        Optional.of(plan.changedAt()),
        plan.version());
  }

  /** まだ保存がない花材の、空の入荷予定。 */
  static ArrivalPlanView empty(String materialId) {
    return new ArrivalPlanView(materialId, List.of(), Optional.empty(), 0);
  }
}
