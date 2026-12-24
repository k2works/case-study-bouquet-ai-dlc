package com.bouquet.inventory.internal;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.stream.Stream;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * 在庫と入荷予定の書き込みです（BR26.1〜BR26.3）。呼ぶ側の取引の中で動かします。
 *
 * <p>版の比べと書き込みは、分けられない 1 つの命令で行います。先に読んで確かめることはしません（NFR8.39、NFR8.40）。
 */
@Repository
class StockWrites {

  private final JdbcClient jdbc;

  StockWrites(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  /**
   * 記録を、版が合うときだけ書きます。
   *
   * <p>版 0（記録がない）なら挿入し、同時に先に入れた人がいれば、何も書かずに false を返します。版が 1 以上なら更新し、版が違えば何も書かずに false を返します。
   *
   * @return 書いたら true。ほかの人が先に保存していたら false
   */
  boolean saveStock(long itemId, int expectedVersion, Stamp stamp) {
    int rows =
        expectedVersion == 0
            ? jdbc.sql(
                    """
                    insert into inventory.item_stock
                      (item_id, counted_on, version, updated_at, updated_by_staff_id, updated_by_name)
                    values (?, ?, 1, ?, ?, ?)
                    on conflict (item_id) do nothing
                    """)
                .params(itemId, stamp.countedOn(), stamp.at(), stamp.staffId(), stamp.staffName())
                .update()
            : jdbc.sql(
                    """
                    update inventory.item_stock
                    set counted_on = ?, version = version + 1, updated_at = ?,
                      updated_by_staff_id = ?, updated_by_name = ?
                    where item_id = ? and version = ?
                    """)
                .params(
                    stamp.countedOn(),
                    stamp.at(),
                    stamp.staffId(),
                    stamp.staffName(),
                    itemId,
                    expectedVersion)
                .update();
    return rows == 1;
  }

  /** 在庫の行を、すべて置き換えます（BR24.3）。 */
  void replaceLots(long itemId, List<StoredLot> lots) {
    jdbc.sql("delete from inventory.stock_lot where item_id = ?").param(itemId).update();
    // 行ごとに送ると、往復の分だけ遅くなる（NFR1.25）ので、1 つの命令でまとめて足す
    if (!lots.isEmpty()) {
      jdbc.sql(
              "insert into inventory.stock_lot (item_id, arrived_on, quantity) values "
                  + rowsOf(lots.size()))
          .params(
              lots.stream()
                  .flatMap(lot -> Stream.of(itemId, lot.arrivedOn(), lot.quantity()))
                  .toList())
          .update();
    }
  }

  /** 入荷予定を足します。同じ日に複数の件を持てます。 */
  void addArrivals(long itemId, List<NewArrival> arrivals) {
    if (!arrivals.isEmpty()) {
      jdbc.sql(
              "insert into inventory.expected_arrival (item_id, arrives_on, quantity) values "
                  + rowsOf(arrivals.size()))
          .params(
              arrivals.stream()
                  .flatMap(a -> Stream.of(itemId, a.arrivesOn(), a.quantity()))
                  .toList())
          .update();
    }
  }

  /** 3 つの値の行を、指定した数だけ並べた値の並びです。値は入れず、場所だけを作ります。 */
  private static String rowsOf(int count) {
    return String.join(", ", Collections.nCopies(count, "(?, ?, ?)"));
  }

  /** その単品の入荷予定の、日付と数量を直します。その単品の件でなければ、何もせず false を返します。 */
  boolean changeArrival(long itemId, long arrivalId, LocalDate arrivesOn, int quantity) {
    return jdbc.sql(
                """
                update inventory.expected_arrival set arrives_on = ?, quantity = ?
                where arrival_id = ? and item_id = ?
                """)
            .params(arrivesOn, quantity, arrivalId, itemId)
            .update()
        == 1;
  }

  /** その単品の入荷予定を消します。その単品の件でないものは、消しません。消した数を返します。 */
  int deleteArrivals(long itemId, Collection<Long> arrivalIds) {
    int deleted = 0;
    for (long arrivalId : arrivalIds) {
      deleted +=
          jdbc.sql("delete from inventory.expected_arrival where arrival_id = ? and item_id = ?")
              .params(arrivalId, itemId)
              .update();
    }
    return deleted;
  }

  /** 保存の日時と、保存したスタッフです（BR26.3）。 */
  record Stamp(LocalDate countedOn, OffsetDateTime at, long staffId, String staffName) {}

  /** 新しい入荷予定です。 */
  record NewArrival(LocalDate arrivesOn, int quantity) {}
}
