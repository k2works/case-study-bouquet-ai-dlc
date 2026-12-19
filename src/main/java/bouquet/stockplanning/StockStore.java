package bouquet.stockplanning;

import bouquet.shared.database.SqlTime;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * 在庫と予定の読み書き。
 *
 * <p>itemCodes が null のときは、全部の単品を読む。
 */
@Repository
class StockStore {
  private final JdbcClient jdbc;

  StockStore(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  // ---- 入荷分と増減 ----

  void insertLot(StockLot lot) {
    jdbc.sql(
            """
            /* stockplanning.insertLot */
            INSERT INTO stock_lot
              (lot_id, item_code, arrival_date, expiry_date, received_quantity, remaining_quantity,
               origin, purchase_number, version)
            VALUES
              (:lotId, :itemCode, :arrivalDate, :expiryDate, :received, :remaining,
               :origin, :purchaseNumber, :version)
            """)
        .param("lotId", lot.lotId())
        .param("itemCode", lot.itemCode())
        .param("arrivalDate", lot.arrivalDate())
        .param("expiryDate", lot.expiryDate())
        .param("received", lot.receivedQuantity())
        .param("remaining", lot.remainingQuantity())
        .param("origin", lot.origin().name().toLowerCase(Locale.ROOT))
        .param("purchaseNumber", lot.purchaseNumber())
        .param("version", lot.version())
        .update();
  }

  void insertChange(StockChange change) {
    jdbc.sql(
            """
            /* stockplanning.insertChange */
            INSERT INTO stock_change
              (stock_change_id, lot_id, kind, quantity, quantity_before, quantity_after,
               business_date, staff_id, recorded_at)
            VALUES
              (:id, :lotId, :kind, :quantity, :before, :after, :businessDate, :staffId, :recordedAt)
            """)
        .param("id", change.stockChangeId())
        .param("lotId", change.lotId())
        .param("kind", change.kind().name().toLowerCase(Locale.ROOT))
        .param("quantity", change.quantity())
        .param("before", change.quantityBefore())
        .param("after", change.quantityAfter())
        .param("businessDate", change.businessDate())
        .param("staffId", change.staffId())
        .param("recordedAt", SqlTime.toSql(change.recordedAt()))
        .update();
  }

  /** 残りがある入荷分を読む。期限を過ぎたものも含む。 */
  List<StockLot> readRemainingLots(@Nullable Collection<String> itemCodes) {
    return select(
            """
            /* stockplanning.readRemainingLots */
            SELECT * FROM stock_lot WHERE remaining_quantity > 0 %s
            """,
            itemCodes)
        .query((row, number) -> lotOf(row))
        .list();
  }

  // ---- 使用予定 ----

  List<String> findItemsOfOrder(String orderNumber) {
    return jdbc.sql(
            "/* stockplanning.findItemsOfOrder */ SELECT item_code FROM planned_use"
                + " WHERE order_number = :orderNumber")
        .param("orderNumber", orderNumber)
        .query(String.class)
        .list();
  }

  void insertPlannedUse(
      String plannedUseId, String orderNumber, LocalDate shipDate, ItemQuantity use) {
    jdbc.sql(
            """
            /* stockplanning.insertPlannedUse */
            INSERT INTO planned_use (planned_use_id, order_number, item_code, ship_date, quantity)
            VALUES (:id, :orderNumber, :itemCode, :shipDate, :quantity)
            """)
        .param("id", plannedUseId)
        .param("orderNumber", orderNumber)
        .param("itemCode", use.itemCode())
        .param("shipDate", shipDate)
        .param("quantity", use.quantity())
        .update();
  }

  int deletePlannedUses(String orderNumber) {
    return jdbc.sql(
            "/* stockplanning.deletePlannedUses */ DELETE FROM planned_use"
                + " WHERE order_number = :orderNumber")
        .param("orderNumber", orderNumber)
        .update();
  }

  /** 今日以降の使用予定を、保存場所の側で、単品と出荷日ごとに合計して読む。 */
  List<DailyUse> readUsesFrom(LocalDate today, @Nullable Collection<String> itemCodes) {
    return select(
            """
            /* stockplanning.readUses */
            SELECT item_code, ship_date, sum(quantity) AS quantity
            FROM planned_use WHERE ship_date >= :today %s
            GROUP BY item_code, ship_date
            """,
            itemCodes)
        .param("today", today)
        .query((row, number) ->
            new DailyUse(
                row.getString("item_code"),
                row.getObject("ship_date", LocalDate.class),
                row.getInt("quantity")))
        .list();
  }

  // ---- 入荷予定 ----

  List<String> findItemsOfPurchase(String purchaseNumber) {
    return jdbc.sql(
            "/* stockplanning.findItemsOfPurchase */ SELECT item_code FROM planned_arrival"
                + " WHERE purchase_number = :purchaseNumber")
        .param("purchaseNumber", purchaseNumber)
        .query(String.class)
        .list();
  }

  void insertPlannedArrival(PlannedArrival arrival) {
    jdbc.sql(
            """
            /* stockplanning.insertPlannedArrival */
            INSERT INTO planned_arrival (purchase_number, item_code, expected_arrival_date, quantity)
            VALUES (:purchaseNumber, :itemCode, :date, :quantity)
            """)
        .param("purchaseNumber", arrival.purchaseNumber())
        .param("itemCode", arrival.itemCode())
        .param("date", arrival.expectedArrivalDate())
        .param("quantity", arrival.quantity())
        .update();
  }

  int deletePlannedArrival(String purchaseNumber) {
    return jdbc.sql(
            "/* stockplanning.deletePlannedArrival */ DELETE FROM planned_arrival"
                + " WHERE purchase_number = :purchaseNumber")
        .param("purchaseNumber", purchaseNumber)
        .update();
  }

  List<PlannedArrival> readArrivalsFrom(LocalDate today, @Nullable Collection<String> itemCodes) {
    return select(
            """
            /* stockplanning.readArrivals */
            SELECT * FROM planned_arrival WHERE expected_arrival_date >= :today %s
            """,
            itemCodes)
        .param("today", today)
        .query((row, number) ->
            new PlannedArrival(
                row.getString("purchase_number"),
                row.getString("item_code"),
                row.getObject("expected_arrival_date", LocalDate.class),
                row.getInt("quantity")))
        .list();
  }

  // ---- 数えること ----

  ItemCounts countItem(String itemCode) {
    return jdbc.sql(
            """
            /* stockplanning.countItem */
            SELECT
              (SELECT coalesce(sum(remaining_quantity), 0)
                 FROM stock_lot WHERE item_code = :itemCode) AS stock,
              (SELECT count(DISTINCT order_number)
                 FROM planned_use WHERE item_code = :itemCode) AS orders,
              (SELECT count(DISTINCT purchase_number)
                 FROM planned_arrival WHERE item_code = :itemCode) AS purchases
            """)
        .param("itemCode", itemCode)
        .query((row, number) ->
            new ItemCounts(row.getInt("stock"), row.getInt("orders"), row.getInt("purchases")))
        .single();
  }

  // ---- 確認用のデータ（BR6.2、BR6.3） ----

  /** その単品に、番号が prefix で始まらない入荷分か予定があるか。使い終わったもの、過ぎたものも含む。 */
  boolean hasNumbersNotStartingWith(String prefix, String itemCode) {
    return jdbc.sql(
            """
            /* stockplanning.findOtherNumbers */
            SELECT EXISTS (
                     SELECT 1 FROM stock_lot WHERE item_code = :itemCode
                       AND (purchase_number IS NULL OR NOT starts_with(purchase_number, :prefix)))
                OR EXISTS (
                     SELECT 1 FROM planned_use WHERE item_code = :itemCode
                       AND NOT starts_with(order_number, :prefix))
                OR EXISTS (
                     SELECT 1 FROM planned_arrival WHERE item_code = :itemCode
                       AND NOT starts_with(purchase_number, :prefix))
            """)
        .param("itemCode", itemCode)
        .param("prefix", prefix)
        .query(Boolean.class)
        .single();
  }

  /** 番号が prefix で始まる入荷分、増減の記録、予定を消す。表の持ち主だけができる。 */
  CheckDataCounts deleteByNumberPrefix(String prefix, String itemCode) {
    delete(
        """
        /* stockplanning.deleteCheckChanges */
        DELETE FROM stock_change USING stock_lot
        WHERE stock_change.lot_id = stock_lot.lot_id
          AND item_code = :itemCode AND starts_with(purchase_number, :prefix)
        """,
        prefix,
        itemCode);
    var lots =
        delete(
            """
            /* stockplanning.deleteCheckLots */
            DELETE FROM stock_lot
            WHERE item_code = :itemCode AND starts_with(purchase_number, :prefix)
            """,
            prefix,
            itemCode);
    var uses =
        delete(
            """
            /* stockplanning.deleteCheckUses */
            DELETE FROM planned_use
            WHERE item_code = :itemCode AND starts_with(order_number, :prefix)
            """,
            prefix,
            itemCode);
    var arrivals =
        delete(
            """
            /* stockplanning.deleteCheckArrivals */
            DELETE FROM planned_arrival
            WHERE item_code = :itemCode AND starts_with(purchase_number, :prefix)
            """,
            prefix,
            itemCode);
    return new CheckDataCounts(lots, uses, arrivals);
  }

  private int delete(String sql, String prefix, String itemCode) {
    return jdbc.sql(sql).param("prefix", prefix).param("itemCode", itemCode).update();
  }

  private JdbcClient.StatementSpec select(String sql, @Nullable Collection<String> itemCodes) {
    if (itemCodes == null) {
      return jdbc.sql(sql.formatted(""));
    }
    return jdbc.sql(sql.formatted("AND item_code IN (:itemCodes)")).param("itemCodes", itemCodes);
  }

  private static StockLot lotOf(ResultSet row) throws SQLException {
    return new StockLot(
        row.getString("lot_id"),
        row.getString("item_code"),
        row.getObject("arrival_date", LocalDate.class),
        row.getObject("expiry_date", LocalDate.class),
        row.getInt("received_quantity"),
        row.getInt("remaining_quantity"),
        StockLot.Origin.valueOf(row.getString("origin").toUpperCase(Locale.ROOT)),
        row.getString("purchase_number"),
        row.getInt("version"));
  }
}
