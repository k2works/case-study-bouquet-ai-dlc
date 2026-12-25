package bouquet.ordering;

import bouquet.ordering.calculation.DeliveryChangeRules;
import bouquet.shared.database.SqlTime;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** 届け日の変更の履歴の読み書き（BR37.2）。足すことと読むことだけで、更新も削除もしない。受注（{@link Order}）には持たせない。 */
@Repository
class DeliveryChangeStore {
  private final JdbcClient jdbc;

  DeliveryChangeStore(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  /**
   * 履歴を 1 行足す。通し番号は、同じ文の中で最大 + 1 とする。
   *
   * <p>呼ぶ側が受注の行を押さえているので、同じ受注の別の追加は割り込まない。重なれば主キーが断る。
   */
  void append(
      String orderNumber, LocalDate previous, LocalDate next, String staffId, Instant changedAt) {
    jdbc.sql(
            """
            /* ordering.appendDeliveryChange */
            INSERT INTO order_delivery_change
              (order_number, change_no, previous_delivery_date, new_delivery_date, staff_id,
               changed_at)
            SELECT :number, coalesce(max(change_no), 0) + 1, :previous, :next, :staff, :changedAt
            FROM order_delivery_change WHERE order_number = :number
            """)
        .param("number", orderNumber)
        .param("previous", previous)
        .param("next", next)
        .param("staff", staffId)
        .param("changedAt", SqlTime.toSql(changedAt))
        .update();
  }

  /** 1 つの受注の履歴。新しい順。主キーの索引で引く。 */
  List<OrderDeliveryChange> list(String orderNumber) {
    return jdbc.sql(
            """
            /* ordering.listDeliveryChanges */
            SELECT order_number, change_no, previous_delivery_date, new_delivery_date, staff_id,
                   changed_at
            FROM order_delivery_change WHERE order_number = :number ORDER BY change_no DESC
            """)
        .param("number", orderNumber)
        .query((row, n) ->
            new OrderDeliveryChange(
                row.getString("order_number"),
                row.getInt("change_no"),
                row.getObject("previous_delivery_date", LocalDate.class),
                row.getObject("new_delivery_date", LocalDate.class),
                row.getString("staff_id"),
                SqlTime.required(row, "changed_at")))
        .list();
  }

  /** 最新の履歴の新しい届け日が、受注の届け日と違う受注の番号。 */
  List<String> mismatchedOrders() {
    return jdbc.sql(
            """
            /* ordering.historyMismatches */
            SELECT o.order_number
            FROM shop_order o
            JOIN LATERAL (
              SELECT c.new_delivery_date FROM order_delivery_change c
              WHERE c.order_number = o.order_number ORDER BY c.change_no DESC LIMIT 1
            ) latest ON true
            WHERE latest.new_delivery_date <> o.delivery_date
            ORDER BY o.order_number
            """)
        .query(String.class)
        .list();
  }

  /** 履歴のある受注ごとの鎖（通し番号の順）。 */
  Map<String, List<DeliveryChangeRules.Link>> chains() {
    var chains = new LinkedHashMap<String, List<DeliveryChangeRules.Link>>();
    jdbc.sql(
            """
            /* ordering.historyChains */
            SELECT order_number, change_no, previous_delivery_date, new_delivery_date
            FROM order_delivery_change ORDER BY order_number, change_no
            """)
        .query((row, n) -> {
          chains
              .computeIfAbsent(row.getString("order_number"), key -> new ArrayList<>())
              .add(
                  new DeliveryChangeRules.Link(
                      row.getInt("change_no"),
                      row.getObject("previous_delivery_date", LocalDate.class),
                      row.getObject("new_delivery_date", LocalDate.class)));
          return 0;
        })
        .list();
    return chains;
  }
}
