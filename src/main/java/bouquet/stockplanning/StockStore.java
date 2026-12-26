package bouquet.stockplanning;

import bouquet.shared.database.SqlTime;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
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
               business_date, staff_id, recorded_at, submission_key)
            VALUES
              (:id, :lotId, :kind, :quantity, :before, :after, :businessDate, :staffId, :recordedAt,
               :submissionKey)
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
        .param("submissionKey", change.submissionKey())
        .update();
  }

  /** 結束で使った分の増減（種類 bundled、受注番号つき）を足す。quantity は負で、前と後の本数が合うこと。 */
  void insertBundledChange(
      String id,
      String lotId,
      int quantity,
      int before,
      LocalDate businessDate,
      String orderNumber,
      @Nullable String staffId,
      java.time.Instant recordedAt) {
    jdbc.sql(
            """
            /* stockplanning.insertBundledChange */
            INSERT INTO stock_change
              (stock_change_id, lot_id, kind, quantity, quantity_before, quantity_after,
               business_date, order_number, staff_id, recorded_at)
            VALUES
              (:id, :lotId, 'bundled', :quantity, :before, :after, :businessDate, :orderNumber,
               :staffId, :recordedAt)
            """)
        .param("id", id)
        .param("lotId", lotId)
        .param("quantity", quantity)
        .param("before", before)
        .param("after", before + quantity)
        .param("businessDate", businessDate)
        .param("orderNumber", orderNumber)
        .param("staffId", staffId)
        .param("recordedAt", SqlTime.toSql(recordedAt))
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

  // ---- 廃棄、修正、使い始め ----

  Optional<StockLot> findLot(String lotId) {
    return jdbc.sql("/* stockplanning.findLot */ SELECT * FROM stock_lot WHERE lot_id = :lotId")
        .param("lotId", lotId)
        .query((row, number) -> lotOf(row))
        .optional();
  }

  /** 入荷分の行を、まとまりが終わるまで押さえて読む。 */
  Optional<StockLot> lockLot(String lotId) {
    return jdbc.sql(
            "/* stockplanning.lockLot */ SELECT * FROM stock_lot WHERE lot_id = :lotId FOR UPDATE")
        .param("lotId", lotId)
        .query((row, number) -> lotOf(row))
        .optional();
  }

  /** 読んだときの版が今も同じときだけ、残りを書き換え、版を 1 上げる。違えば何もしない。 */
  boolean updateLot(String lotId, int remaining, int readVersion) {
    return jdbc.sql(
                """
                /* stockplanning.updateLot */
                UPDATE stock_lot SET remaining_quantity = :remaining, version = version + 1
                WHERE lot_id = :lotId AND version = :readVersion
                """)
            .param("remaining", remaining)
            .param("lotId", lotId)
            .param("readVersion", readVersion)
            .update()
        > 0;
  }

  Optional<StockChange> findChangeByKey(String submissionKey) {
    return jdbc.sql(
            "/* stockplanning.findChangeByKey */ SELECT * FROM stock_change"
                + " WHERE submission_key = :key")
        .param("key", submissionKey)
        .query((row, number) -> changeOf(row))
        .optional();
  }

  /** 入荷分の、最後の増減。先に変わっていたことを、だれがいつ変えたかで伝えるために読む。 */
  Optional<StockChange> lastChangeOf(String lotId) {
    return jdbc.sql(
            """
            /* stockplanning.lastChangeOf */
            SELECT * FROM stock_change WHERE lot_id = :lotId
            ORDER BY recorded_at DESC, stock_change_id DESC LIMIT 1
            """)
        .param("lotId", lotId)
        .query((row, number) -> changeOf(row))
        .optional();
  }

  /** 単品の、残りのある入荷分を、入荷日の古い順に読む。 */
  List<StockLot> readLotsOfItem(String itemCode) {
    return jdbc.sql(
            """
            /* stockplanning.readLotsOfItem */
            SELECT * FROM stock_lot WHERE item_code = :itemCode AND remaining_quantity > 0
            ORDER BY arrival_date, lot_id
            """)
        .param("itemCode", itemCode)
        .query((row, number) -> lotOf(row))
        .list();
  }

  /** 期限が今日以前で残りのある入荷分を、期限の古い順に読む。 */
  List<StockLot> readExpiredLots(LocalDate today, int limit, int offset) {
    return jdbc.sql(
            """
            /* stockplanning.readExpiredLots */
            SELECT * FROM stock_lot WHERE remaining_quantity > 0 AND expiry_date <= :today
            ORDER BY expiry_date, arrival_date, lot_id LIMIT :limit OFFSET :offset
            """)
        .param("today", today)
        .param("limit", limit)
        .param("offset", offset)
        .query((row, number) -> lotOf(row))
        .list();
  }

  int countExpiredLots(LocalDate today) {
    return jdbc.sql(
            "/* stockplanning.countExpiredLots */ SELECT count(*) FROM stock_lot"
                + " WHERE remaining_quantity > 0 AND expiry_date <= :today")
        .param("today", today)
        .query(Integer.class)
        .single();
  }

  /** 発注した入荷分の、入荷日が期間の中にあるものの入荷本数を、単品ごとに合計する（BR16.1）。 */
  Map<String, Integer> sumReceived(LocalDate from, LocalDate to) {
    return sums(
        jdbc.sql(
            """
            /* stockplanning.sumReceived */
            SELECT item_code, sum(received_quantity) AS total FROM stock_lot
            WHERE origin = 'purchase' AND arrival_date BETWEEN :from AND :to
            GROUP BY item_code
            """),
        from,
        to);
  }

  /** 発注した入荷分の、記録した日が期間の中にある、廃棄と傷みで減らした本数を、単品ごとに合計する。 */
  Map<String, Integer> sumDisposed(LocalDate from, LocalDate to) {
    return sums(
        jdbc.sql(
            """
            /* stockplanning.sumDisposed */
            SELECT l.item_code, sum(-c.quantity) AS total
            FROM stock_change c JOIN stock_lot l ON l.lot_id = c.lot_id
            WHERE c.kind IN ('disposed', 'damaged') AND l.origin = 'purchase'
              AND c.business_date BETWEEN :from AND :to
            GROUP BY l.item_code
            """),
        from,
        to);
  }

  private static Map<String, Integer> sums(
      JdbcClient.StatementSpec sql, LocalDate from, LocalDate to) {
    var found = new HashMap<String, Integer>();
    sql.param("from", from)
        .param("to", to)
        .query((row, number) -> found.put(row.getString("item_code"), row.getInt("total")))
        .list();
    return Map.copyOf(found);
  }

  List<PlannedUse> readUsesOfOrder(String orderNumber) {
    return jdbc.sql(
            "/* stockplanning.readUsesOfOrder */ SELECT * FROM planned_use"
                + " WHERE order_number = :orderNumber")
        .param("orderNumber", orderNumber)
        .query((row, number) ->
            new PlannedUse(
                row.getString("order_number"),
                row.getString("item_code"),
                row.getObject("ship_date", LocalDate.class),
                row.getInt("quantity")))
        .list();
  }

  /** 出荷日が today 以降の使用予定を、受注の番号ごとに数える。確認用の番号（CHECK-）は含めない。 */
  List<PlannedUseTotal> readUseTotals(LocalDate today) {
    return jdbc.sql(
            """
            /* stockplanning.readUseTotals */
            SELECT order_number, count(*) AS rows, sum(quantity) AS quantity
            FROM planned_use
            WHERE ship_date >= :today AND order_number NOT LIKE 'CHECK-%'
            GROUP BY order_number ORDER BY order_number
            """)
        .param("today", today)
        .query((row, number) ->
            new PlannedUseTotal(
                row.getString("order_number"), row.getInt("rows"), row.getInt("quantity")))
        .list();
  }

  /** 出荷日が from 以降の、単品を使う受注の番号を、注文番号の順に読む（BR17.2）。 */
  List<OrderUse> readOrderNumbers(Collection<String> itemCodes, LocalDate from) {
    if (itemCodes.isEmpty()) {
      return List.of();
    }
    return jdbc.sql(
            """
            /* stockplanning.readOrderNumbers */
            SELECT item_code, ship_date, order_number FROM planned_use
            WHERE ship_date >= :from AND item_code IN (:itemCodes)
            ORDER BY item_code, ship_date, order_number
            """)
        .param("from", from)
        .param("itemCodes", itemCodes)
        .query((row, number) ->
            new OrderUse(
                row.getString("item_code"),
                row.getObject("ship_date", LocalDate.class),
                row.getString("order_number")))
        .list();
  }

  /** 残りが、増減の合計と合わない入荷分の番号（NFR9.9）。 */
  List<String> lotsOutOfBalance() {
    return jdbc.sql(
            """
            /* stockplanning.lotsOutOfBalance */
            SELECT l.lot_id FROM stock_lot l
            LEFT JOIN stock_change c ON c.lot_id = l.lot_id
            GROUP BY l.lot_id, l.remaining_quantity
            HAVING coalesce(sum(c.quantity), 0) <> l.remaining_quantity
            ORDER BY l.lot_id
            """)
        .query(String.class)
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

  private static StockChange changeOf(ResultSet row) throws SQLException {
    return new StockChange(
        row.getString("stock_change_id"),
        row.getString("lot_id"),
        StockChange.Kind.valueOf(row.getString("kind").toUpperCase(Locale.ROOT)),
        row.getInt("quantity"),
        row.getInt("quantity_before"),
        row.getInt("quantity_after"),
        row.getObject("business_date", LocalDate.class),
        row.getString("staff_id"),
        SqlTime.required(row, "recorded_at"),
        row.getString("submission_key"));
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
