package com.bouquet.inventory.internal;

import org.springframework.jdbc.core.JdbcTemplate;

/** テストで、在庫の表に行を直接入れます。 */
final class StockRows {

  private StockRows() {}

  /** 在庫の記録を入れます。更新者は「例 花子」です。 */
  static void stock(JdbcTemplate jdbc, long itemId, String countedOn, int version) {
    jdbc.update(
        """
        insert into inventory.item_stock
          (item_id, counted_on, version, updated_at, updated_by_staff_id, updated_by_name)
        values (?, ?::date, ?, timestamptz '2026-12-20T09:00:00+09:00', 7, '例 花子')
        """,
        itemId,
        countedOn,
        version);
  }

  static void lot(JdbcTemplate jdbc, long itemId, String arrivedOn, int quantity) {
    jdbc.update(
        "insert into inventory.stock_lot (item_id, arrived_on, quantity) values (?, ?::date, ?)",
        itemId,
        arrivedOn,
        quantity);
  }

  /** 入荷予定を入れ、その番号を返します。 */
  static long arrival(JdbcTemplate jdbc, long itemId, String arrivesOn, int quantity) {
    return jdbc.queryForObject(
        """
        insert into inventory.expected_arrival (item_id, arrives_on, quantity)
        values (?, ?::date, ?) returning arrival_id
        """,
        Long.class,
        itemId,
        arrivesOn,
        quantity);
  }
}
