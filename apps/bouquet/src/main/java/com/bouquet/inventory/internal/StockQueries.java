package com.bouquet.inventory.internal;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** 在庫と入荷予定の読み取りです（NFR1.28、NFR1.29）。 */
@Repository
class StockQueries {

  private static final ZoneOffset JAPAN = ZoneOffset.ofHours(9);

  private final JdbcClient jdbc;

  StockQueries(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  /** 数えた単品と、その数えた日を、1 回で読みます。数えていない単品は含みません。 */
  List<Counted> counts() {
    return jdbc.sql("select item_id, counted_on from inventory.item_stock order by item_id")
        .query((row, i) -> new Counted(row.getLong("item_id"), date(row, "counted_on")))
        .list();
  }

  /** 保存の順番の、版の軽い読み取りです（BR26.4）。記録がなければ 0 です。 */
  int version(long itemId) {
    return jdbc.sql("select version from inventory.item_stock where item_id = ?")
        .param(itemId)
        .query(Integer.class)
        .optional()
        .orElse(0);
  }

  Optional<StoredStock> stock(long itemId) {
    return jdbc.sql(
            """
            select version, counted_on, updated_at, updated_by_staff_id, updated_by_name
            from inventory.item_stock where item_id = ?
            """)
        .param(itemId)
        .query((row, i) ->
            new StoredStock(
                row.getInt("version"),
                date(row, "counted_on"),
                row.getObject("updated_at", OffsetDateTime.class).withOffsetSameInstant(JAPAN),
                row.getLong("updated_by_staff_id"),
                row.getString("updated_by_name")))
        .optional();
  }

  /** 入荷日の早い順です。 */
  List<StoredLot> lots(long itemId) {
    return jdbc.sql(
            "select arrived_on, quantity from inventory.stock_lot where item_id = ? order by arrived_on")
        .param(itemId)
        .query((row, i) -> new StoredLot(date(row, "arrived_on"), row.getInt("quantity")))
        .list();
  }

  /** 数えた日以降の入荷予定です。それより前の件は読みません（BR25.3）。 */
  List<StoredArrival> arrivalsFrom(long itemId, LocalDate from) {
    return jdbc.sql(
            """
            select arrival_id, arrives_on, quantity from inventory.expected_arrival
            where item_id = ? and arrives_on >= ? order by arrives_on, arrival_id
            """)
        .param(itemId)
        .param(from)
        .query(StockQueries::arrival)
        .list();
  }

  /** 見えない件を含む、その単品のすべての入荷予定です。保存の検査に使います。 */
  List<StoredArrival> allArrivals(long itemId) {
    return jdbc.sql(
            """
            select arrival_id, arrives_on, quantity from inventory.expected_arrival
            where item_id = ? order by arrives_on, arrival_id
            """)
        .param(itemId)
        .query(StockQueries::arrival)
        .list();
  }

  private static StoredArrival arrival(ResultSet row, int rowNumber) throws SQLException {
    return new StoredArrival(
        row.getLong("arrival_id"), date(row, "arrives_on"), row.getInt("quantity"));
  }

  private static LocalDate date(ResultSet row, String column) throws SQLException {
    return row.getObject(column, LocalDate.class);
  }

  /** 数えた単品と、数えた日です。 */
  record Counted(long itemId, LocalDate countedOn) {}
}
