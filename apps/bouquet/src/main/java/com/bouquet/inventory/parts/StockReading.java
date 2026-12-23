package com.bouquet.inventory.parts;

import java.time.LocalDate;
import java.util.List;

/**
 * 数えた在庫と入荷予定です（契約 C6）。
 *
 * @param countedOn 最後に数えた日。一度も数えていなければ null
 * @param lots 入荷日ごとの在庫。入荷日の早い順。すべて数えた日より前
 * @param arrivals 入荷予定。入荷する日の早い順。数えた日以降、読む最後の日まで
 */
public record StockReading(
    LocalDate countedOn, List<LotQuantity> lots, List<ArrivalQuantity> arrivals) {

  public StockReading {
    lots = List.copyOf(lots);
    arrivals = List.copyOf(arrivals);
  }

  /** 一度も数えていない単品の内容です。 */
  public static StockReading notCounted() {
    return new StockReading(null, List.of(), List.of());
  }
}
