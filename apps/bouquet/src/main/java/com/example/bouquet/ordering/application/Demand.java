package com.example.bouquet.ordering.application;

import com.example.bouquet.ordering.domain.MaterialDemand;
import java.time.LocalDate;

/**
 * 日ごとの出庫予定（CT6）。
 *
 * @param materialId 花材の番号
 * @param shippingDate 出荷日
 * @param quantity 本数の合計
 */
public record Demand(String materialId, LocalDate shippingDate, long quantity) {

  static Demand of(MaterialDemand demand) {
    return new Demand(demand.materialId(), demand.shippingDate(), demand.quantity());
  }
}
