package com.bouquet.projection.internal;

import java.time.LocalDate;
import java.util.List;

/**
 * 計算に渡す値の全部です。計算は、これだけで結果が決まります。注文番号や得意先の項目は持ちません（ADR-001）。
 *
 * @param today 操作の初めに 1 回だけ求めた日本時間の日付
 * @param countedOn 最後に数えた日。なければ null
 * @param lots 数えた在庫の行
 * @param arrivals 入荷予定
 * @param outbound 出庫予定。出荷日ごとの数量
 */
record ProjectionInput(
    LocalDate today,
    LocalDate countedOn,
    List<Lot> lots,
    List<Arrival> arrivals,
    List<Outbound> outbound) {

  ProjectionInput {
    lots = List.copyOf(lots);
    arrivals = List.copyOf(arrivals);
    outbound = List.copyOf(outbound);
  }

  /** 数えた在庫の 1 行です。 */
  record Lot(int quantity, LocalDate usableUntil) {}

  /** 入荷予定です。 */
  record Arrival(LocalDate arrivesOn, int quantity, LocalDate usableUntil) {}

  /** 出庫予定です。 */
  record Outbound(LocalDate shippingDate, int quantity) {}
}
