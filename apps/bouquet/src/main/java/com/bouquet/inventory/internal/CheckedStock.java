package com.bouquet.inventory.internal;

import java.time.LocalDate;
import java.util.List;

/**
 * 検査を通った、保存する内容です。
 *
 * @param lots 在庫の行。前の行はすべて、これに置き換わる
 */
record CheckedStock(LocalDate countedOn, List<StoredLot> lots, ArrivalChanges arrivals) {

  /** 入荷予定の、追加、修正、削除です。入力にない件は、ここに現れず、そのまま残ります。 */
  record ArrivalChanges(
      List<StockWrites.NewArrival> added, List<Change> changed, List<Long> deleted) {

    /** 日付か数量を変える件です。 */
    record Change(long arrivalId, LocalDate arrivesOn, int quantity) {}
  }

  int lotQuantity() {
    return lots.stream().mapToInt(StoredLot::quantity).sum();
  }
}
