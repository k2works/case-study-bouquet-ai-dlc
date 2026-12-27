package bouquet.ordering;

import bouquet.shared.database.SqlTime;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** 受注とその材料の読み書き。 */
@Repository
class OrderStore {
  private final JdbcClient jdbc;

  OrderStore(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  void insert(Order order) {
    jdbc.sql(
            """
            /* ordering.insertOrder */
            INSERT INTO shop_order
              (order_number, customer_id, submission_key, product_code, product_name, price,
               delivery_date, ship_date, recipient_name, recipient_address, recipient_phone,
               sender_name, message, status, ordered_at)
            VALUES
              (:number, :customerId, :key, :productCode, :productName, :price, :delivery, :ship,
               :name, :address, :phone, :sender, :message, 'accepted', :orderedAt)
            """)
        .param("number", order.orderNumber())
        .param("customerId", order.customerId())
        .param("key", order.submissionKey())
        .param("productCode", order.productCode())
        .param("productName", order.productName())
        .param("price", order.price())
        .param("delivery", order.deliveryDate())
        .param("ship", order.shipDate())
        .param("name", order.recipientName())
        .param("address", order.recipientAddress())
        .param("phone", order.recipientPhone())
        .param("sender", order.senderName())
        .param("message", order.message())
        .param("orderedAt", SqlTime.toSql(order.orderedAt()))
        .update();
    for (var material : order.materials()) {
      jdbc.sql(
              "/* ordering.insertMaterial */ INSERT INTO shop_order_material"
                  + " (order_number, item_code, quantity) VALUES (:number, :item, :quantity)")
          .param("number", order.orderNumber())
          .param("item", material.itemCode())
          .param("quantity", material.quantity())
          .update();
    }
  }

  Optional<Order> findBySubmissionKey(String key) {
    return one(
        "/* ordering.findOrderByKey */ SELECT * FROM shop_order WHERE submission_key = :value",
        key);
  }

  Optional<Order> find(String orderNumber) {
    return one(
        "/* ordering.findOrder */ SELECT * FROM shop_order WHERE order_number = :value",
        orderNumber);
  }

  /** 受注の行を、まとまりが終わるまで押さえる。 */
  Optional<Order> lock(String orderNumber) {
    return one(
        "/* ordering.lockOrder */ SELECT * FROM shop_order WHERE order_number = :value FOR UPDATE",
        orderNumber);
  }

  private Optional<Order> one(String sql, String value) {
    var rows = jdbc.sql(sql).param("value", value).query((row, n) -> orderOf(row)).list();
    return rows.isEmpty() ? Optional.empty() : Optional.of(withMaterials(rows).getFirst());
  }

  /** 状態を、版つきで変える。状態と日付は同じ 1 回の更新で書く（表の制約のため）。 */
  boolean updateStatus(
      String orderNumber,
      int version,
      String status,
      @Nullable LocalDate shippedOn,
      @Nullable LocalDate couldNotShipOn) {
    return jdbc.sql(
                """
                /* ordering.updateStatus */
                UPDATE shop_order
                SET status = :status, shipped_on = :shippedOn, could_not_ship_on = :couldNotShipOn,
                    version = version + 1
                WHERE order_number = :number AND version = :version
                """)
            .param("status", status)
            .param("shippedOn", shippedOn)
            .param("couldNotShipOn", couldNotShipOn)
            .param("number", orderNumber)
            .param("version", version)
            .update()
        == 1;
  }

  /**
   * 届け日と出荷日（届け日の前日）を、版つきで変える（U6）。受付済みの受注だけ。表の制約のため、2 つの日付は同じ 1 回の更新で書く。
   *
   * @return 1 行変えたとき true。版か状態が違えば何も変えず false
   */
  boolean updateDelivery(String orderNumber, int version, LocalDate deliveryDate) {
    return jdbc.sql(
                """
                /* ordering.updateDelivery */
                UPDATE shop_order
                SET delivery_date = :delivery, ship_date = :delivery - 1, version = version + 1
                WHERE order_number = :number AND version = :version AND status = 'accepted'
                """)
            .param("delivery", deliveryDate)
            .param("number", orderNumber)
            .param("version", version)
            .update()
        == 1;
  }

  /** 得意先の履歴。新しい注文を先に、offset から limit 件。 */
  List<Order> listOfCustomer(String customerId, int offset, int limit) {
    var rows =
        jdbc.sql(
                "/* ordering.listOrdersOfCustomer */ SELECT * FROM shop_order"
                    + " WHERE customer_id = :customerId ORDER BY order_number DESC"
                    + " LIMIT :limit OFFSET :offset")
            .param("customerId", customerId)
            .param("limit", limit)
            .param("offset", offset)
            .query((row, n) -> orderOf(row))
            .list();
    return withMaterials(rows);
  }

  int countOfCustomer(String customerId) {
    return jdbc.sql(
            "/* ordering.countOrdersOfCustomer */ SELECT count(*) FROM shop_order"
                + " WHERE customer_id = :customerId")
        .param("customerId", customerId)
        .query(Integer.class)
        .single();
  }

  /** 受付済みで、出荷日が today 以降の受注ごとの、材料の行数と本数。 */
  List<OrderTotal> acceptedTotals(LocalDate today) {
    return jdbc.sql(
            """
            /* ordering.acceptedTotals */
            SELECT o.order_number, count(m.item_code) AS rows, coalesce(sum(m.quantity), 0) AS quantity
            FROM shop_order o JOIN shop_order_material m ON m.order_number = o.order_number
            WHERE o.status = 'accepted' AND o.ship_date >= :today
            GROUP BY o.order_number ORDER BY o.order_number
            """)
        .param("today", today)
        .query((row, n) ->
            new OrderTotal(
                row.getString("order_number"), row.getInt("rows"), row.getInt("quantity")))
        .list();
  }

  // ---- 結束と出荷（U7） ----

  /** 出荷日が shipDate で、状態が status の受注を、注文番号の順に（材料つきで）読む。 */
  List<Order> listByShipDate(String status, LocalDate shipDate) {
    return withMaterials(
        jdbc.sql(
                "/* ordering.listByShipDate */ SELECT * FROM shop_order"
                    + " WHERE status = :status AND ship_date = :shipDate ORDER BY order_number")
            .param("status", status)
            .param("shipDate", shipDate)
            .query((row, n) -> orderOf(row))
            .list());
  }

  /** 出荷日が today より前で、出荷も出荷できずも記録されていない受注（受付済みと結束済み）。出荷日の古い順に limit 件。 */
  List<Order> listUnrecorded(LocalDate today, int limit) {
    return jdbc.sql(
            """
            /* ordering.listUnrecorded */
            SELECT * FROM shop_order
            WHERE status IN ('accepted', 'bundled') AND ship_date < :today
            ORDER BY ship_date, order_number LIMIT :limit
            """)
        .param("today", today)
        .param("limit", limit)
        .query((row, n) -> orderOf(row))
        .list();
  }

  int countUnrecorded(LocalDate today) {
    return jdbc.sql(
            "/* ordering.countUnrecorded */ SELECT count(*) FROM shop_order"
                + " WHERE status IN ('accepted', 'bundled') AND ship_date < :today")
        .param("today", today)
        .query(Integer.class)
        .single();
  }

  /** 出荷日が today で、まだ終わっていない受注（受付済みと結束済み）の数。 */
  int countOpenOn(LocalDate today) {
    return jdbc.sql(
            "/* ordering.countOpenOn */ SELECT count(*) FROM shop_order"
                + " WHERE status IN ('accepted', 'bundled') AND ship_date = :today")
        .param("today", today)
        .query(Integer.class)
        .single();
  }

  /** 出荷できずにした日が from 以上 to 未満の受注の数を、月ごとに。 */
  java.util.Map<java.time.YearMonth, Integer> couldNotShipByMonth(LocalDate from, LocalDate to) {
    var found = new java.util.HashMap<java.time.YearMonth, Integer>();
    jdbc.sql(
            """
            /* ordering.couldNotShipByMonth */
            SELECT to_char(could_not_ship_on, 'YYYY-MM') AS month, count(*) AS total
            FROM shop_order
            WHERE status = 'could-not-ship' AND could_not_ship_on >= :from AND could_not_ship_on < :to
            GROUP BY 1
            """)
        .param("from", from)
        .param("to", to)
        .query((row, n) ->
            found.put(java.time.YearMonth.parse(row.getString("month")), row.getInt("total")))
        .list();
    return found;
  }

  /** 出荷できずにした日が from 以上 to 未満の受注を、出荷できずにした日、注文番号の順に。 */
  List<Order> listCouldNotShip(LocalDate from, LocalDate to) {
    return withMaterials(
        jdbc.sql(
                "/* ordering.listCouldNotShip */ SELECT * FROM shop_order"
                    + " WHERE status = 'could-not-ship' AND could_not_ship_on >= :from"
                    + " AND could_not_ship_on < :to ORDER BY could_not_ship_on, order_number")
            .param("from", from)
            .param("to", to)
            .query((row, n) -> orderOf(row))
            .list());
  }

  // ---- 結束の整合の確認（BR44.3）。確認用の番号（CHECK-）は数えない。 ----

  /** 結束済みか出荷済みなのに、受注番号つきの結束の行がない受注。 */
  List<String> bundleRecordMissing() {
    return jdbc.sql(
            """
            /* ordering.bundleRecordMissing */
            SELECT o.order_number FROM shop_order o
            WHERE o.status IN ('bundled', 'shipped') AND o.order_number NOT LIKE 'CHECK-%'
              AND NOT EXISTS (SELECT 1 FROM stock_change c WHERE c.order_number = o.order_number)
            ORDER BY o.order_number
            """)
        .query(String.class)
        .list();
  }

  /** 結束した本数の合計が、受注の写した構成の本数の合計と違う受注（結束の行があるものだけ）。 */
  List<String> bundleQuantityMismatch() {
    return jdbc.sql(
            """
            /* ordering.bundleQuantityMismatch */
            SELECT o.order_number
            FROM shop_order o
            JOIN (SELECT order_number, sum(-quantity) AS bundled
                    FROM stock_change WHERE order_number IS NOT NULL GROUP BY order_number) b
              ON b.order_number = o.order_number
            JOIN (SELECT order_number, sum(quantity) AS wanted
                    FROM shop_order_material GROUP BY order_number) m
              ON m.order_number = o.order_number
            WHERE o.status IN ('bundled', 'shipped') AND o.order_number NOT LIKE 'CHECK-%'
              AND b.bundled <> m.wanted
            ORDER BY o.order_number
            """)
        .query(String.class)
        .list();
  }

  /** 受注番号つきの結束の行が、結束済みでも出荷済みでもない受注（ない受注を含む）のもの。 */
  List<String> bundleRecordOrphan() {
    return jdbc.sql(
            """
            /* ordering.bundleRecordOrphan */
            SELECT DISTINCT c.order_number
            FROM stock_change c LEFT JOIN shop_order o ON o.order_number = c.order_number
            WHERE c.order_number IS NOT NULL AND c.order_number NOT LIKE 'CHECK-%'
              AND (o.order_number IS NULL OR o.status NOT IN ('bundled', 'shipped'))
            ORDER BY c.order_number
            """)
        .query(String.class)
        .list();
  }

  /** 結束済み、出荷済み、出荷できず、取り消しなのに、使用予定が残っている受注。 */
  List<String> plannedUseLeft() {
    return jdbc.sql(
            """
            /* ordering.plannedUseLeft */
            SELECT DISTINCT u.order_number
            FROM planned_use u JOIN shop_order o ON o.order_number = u.order_number
            WHERE o.status <> 'accepted' AND u.order_number NOT LIKE 'CHECK-%'
            ORDER BY u.order_number
            """)
        .query(String.class)
        .list();
  }

  /**
   * 期限が過ぎた受注の個人情報を、注文番号の順に limit 件まで消す。消した番号を、注文番号の順に返す。
   *
   * <p>消すのは個人情報の 5 つと消した日時だけ。版、状態、日付、商品、価格、材料は変えない。選び出しは、V8 の部分索引（消していない受注だけ）を使う。
   *
   * @param cutoff 数え始めの日がこの日以前の受注が対象（{@code RetentionCutoff.latestExpiredCountDate}）
   * @param after この番号より後だけを対象にする。なければ最初から
   */
  List<String> anonymizeExpired(
      LocalDate cutoff, int limit, @Nullable String after, java.time.Instant at) {
    var erased =
        jdbc.sql(
                """
                /* ordering.anonymizeExpired */
                WITH picked AS (
                  -- 2 つの部分索引（出荷済みと、そのほか）を 1 つずつ読む。OR で 1 文にすると、
                  -- 主キー順に全件を読んで捨てる計画になる（NFR1.50）。
                  SELECT order_number FROM (
                    SELECT order_number FROM shop_order
                      WHERE anonymized_at IS NULL AND status = 'shipped'
                        AND shipped_on <= :cutoff AND order_number > :after
                    UNION ALL
                    SELECT order_number FROM shop_order
                      WHERE anonymized_at IS NULL AND status <> 'shipped'
                        AND delivery_date <= :cutoff AND order_number > :after) u
                   ORDER BY order_number
                   LIMIT :limit),
                target AS (
                  SELECT order_number FROM shop_order
                   WHERE order_number IN (SELECT order_number FROM picked)
                     AND anonymized_at IS NULL
                   ORDER BY order_number
                   FOR UPDATE)
                UPDATE shop_order o
                   SET recipient_name = NULL, recipient_address = NULL, recipient_phone = NULL,
                       sender_name = NULL, message = NULL, anonymized_at = :at
                  FROM target
                 WHERE o.order_number = target.order_number
                RETURNING o.order_number
                """)
            .param("after", after == null ? "" : after)
            .param("cutoff", cutoff)
            .param("limit", limit)
            .param("at", SqlTime.toSql(at))
            .query(String.class)
            .list();
    return erased.stream().sorted().toList();
  }

  /** 得意先のすべての受注（状態を問わない）の個人情報を消す。消した分を含め、全部の注文番号を順に返す。何度行っても同じ。 */
  List<String> anonymizeOfCustomer(String customerId, java.time.Instant at) {
    jdbc.sql(
            """
            /* ordering.anonymizeOfCustomer */
            WITH target AS (
              SELECT order_number FROM shop_order
               WHERE customer_id = :customerId AND anonymized_at IS NULL
               ORDER BY order_number
               FOR UPDATE)
            UPDATE shop_order o
               SET recipient_name = NULL, recipient_address = NULL, recipient_phone = NULL,
                   sender_name = NULL, message = NULL, anonymized_at = :at
              FROM target
             WHERE o.order_number = target.order_number
            """)
        .param("customerId", customerId)
        .param("at", SqlTime.toSql(at))
        .update();
    return orderNumbersOfCustomer(customerId);
  }

  /** 得意先の全受注の注文番号。順に。 */
  List<String> orderNumbersOfCustomer(String customerId) {
    return jdbc.sql(
            "/* ordering.orderNumbersOfCustomer */ SELECT order_number FROM shop_order"
                + " WHERE customer_id = :customerId ORDER BY order_number")
        .param("customerId", customerId)
        .query(String.class)
        .list();
  }

  /** 得意先の、出荷前（受付済みと結束済み）の受注。注文番号の順。 */
  List<UnshippedOrder> unshippedOfCustomer(String customerId) {
    return jdbc.sql(
            "/* ordering.unshippedOfCustomer */ SELECT order_number, status FROM shop_order"
                + " WHERE customer_id = :customerId AND status IN ('accepted', 'bundled')"
                + " ORDER BY order_number")
        .param("customerId", customerId)
        .query((row, number) ->
            new UnshippedOrder(row.getString("order_number"), row.getString("status")))
        .list();
  }

  /** 受注の表の最大の注文番号の数。なければ 0。 */
  long maxOrderNumber() {
    return jdbc.sql(
            "/* ordering.maxOrderNumber */ SELECT coalesce(max(CAST(substr(order_number, 2) AS"
                + " integer)), 0) FROM shop_order")
        .query(Long.class)
        .single();
  }

  /** 検索。条件の組み立ては OrderSearch が行い、ここは文と値を受け取って読む。 */
  List<Order> search(String where, java.util.Map<String, Object> params, int offset, int limit) {
    var statement =
        jdbc.sql(
            "/* ordering.searchOrders */ SELECT * FROM shop_order "
                + where
                + " ORDER BY order_number DESC LIMIT :limit OFFSET :offset");
    for (var entry : params.entrySet()) {
      statement = statement.param(entry.getKey(), entry.getValue());
    }
    return withMaterials(
        statement
            .param("limit", limit)
            .param("offset", offset)
            .query((row, n) -> orderOf(row))
            .list());
  }

  int count(String where, java.util.Map<String, Object> params) {
    var statement =
        jdbc.sql("/* ordering.countSearchedOrders */ SELECT count(*) FROM shop_order " + where);
    for (var entry : params.entrySet()) {
      statement = statement.param(entry.getKey(), entry.getValue());
    }
    return statement.query(Integer.class).single();
  }

  private List<Order> withMaterials(List<Order> orders) {
    if (orders.isEmpty()) {
      return orders;
    }
    var numbers = orders.stream().map(Order::orderNumber).toList();
    var materials = new LinkedHashMap<String, List<OrderMaterial>>();
    jdbc.sql(
            "/* ordering.readMaterials */ SELECT order_number, item_code, quantity"
                + " FROM shop_order_material WHERE order_number IN (:numbers)"
                + " ORDER BY order_number, item_code")
        .param("numbers", numbers)
        .query((row, n) -> {
          materials
              .computeIfAbsent(row.getString("order_number"), key -> new ArrayList<>())
              .add(new OrderMaterial(row.getString("item_code"), row.getInt("quantity")));
          return 0;
        })
        .list();
    return orders.stream()
        .map(order ->
            new Order(
                order.orderNumber(),
                order.customerId(),
                order.submissionKey(),
                order.productCode(),
                order.productName(),
                order.price(),
                List.copyOf(materials.getOrDefault(order.orderNumber(), List.of())),
                order.deliveryDate(),
                order.shipDate(),
                order.recipientName(),
                order.recipientAddress(),
                order.recipientPhone(),
                order.senderName(),
                order.message(),
                order.status(),
                order.orderedAt(),
                order.shippedOn(),
                order.couldNotShipOn(),
                order.anonymizedAt(),
                order.version()))
        .collect(Collectors.toList());
  }

  /** 材料を持たない形で読む。材料は withMaterials が足す。 */
  private static Order orderOf(ResultSet row) throws SQLException {
    return new Order(
        row.getString("order_number"),
        row.getString("customer_id"),
        row.getString("submission_key"),
        row.getString("product_code"),
        row.getString("product_name"),
        row.getInt("price"),
        List.of(),
        row.getObject("delivery_date", LocalDate.class),
        row.getObject("ship_date", LocalDate.class),
        row.getString("recipient_name"),
        row.getString("recipient_address"),
        row.getString("recipient_phone"),
        row.getString("sender_name"),
        row.getString("message"),
        row.getString("status"),
        SqlTime.required(row, "ordered_at"),
        row.getObject("shipped_on", LocalDate.class),
        row.getObject("could_not_ship_on", LocalDate.class),
        SqlTime.optional(row, "anonymized_at"),
        row.getInt("version"));
  }
}
