package bouquet.purchasing;

import bouquet.shared.database.SqlTime;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** 発注と、発注番号の数え場所の読み書き。 */
@Repository
class PurchaseStore {
  private static final String COLUMNS =
      """
      purchase_number, item_code, supplier_id, supplier_name, supplier_contact, purchase_unit,
      required_quantity, ordered_quantity, ordered_date, expected_arrival_date, status,
      received_date, received_quantity, lot_id, submission_key, receive_submission_key,
      version, created_by, updated_by, updated_at
      """;

  private final JdbcClient jdbc;

  PurchaseStore(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  void insert(PurchaseOrder order) {
    jdbc.sql(
            """
            /* purchasing.insert */
            INSERT INTO purchase_order
              (purchase_number, item_code, supplier_id, supplier_name, supplier_contact,
               purchase_unit, required_quantity, ordered_quantity, ordered_date,
               expected_arrival_date, status, submission_key, version, created_by, updated_by,
               updated_at)
            VALUES
              (:number, :itemCode, :supplierId, :supplierName, :supplierContact, :unit, :required,
               :ordered, :orderedDate, :expected, 'pending', :key, 1, :by, :by, :at)
            """)
        .param("number", order.purchaseNumber())
        .param("itemCode", order.itemCode())
        .param("supplierId", order.supplierId())
        .param("supplierName", order.supplierName())
        .param("supplierContact", order.supplierContact())
        .param("unit", order.purchaseUnit())
        .param("required", order.requiredQuantity())
        .param("ordered", order.orderedQuantity())
        .param("orderedDate", order.orderedDate())
        .param("expected", order.expectedArrivalDate())
        .param("key", order.submissionKey())
        .param("by", order.updatedBy())
        .param("at", SqlTime.toSql(order.updatedAt()))
        .update();
  }

  Optional<PurchaseOrder> find(String purchaseNumber) {
    return jdbc.sql(
            "/* purchasing.find */ SELECT "
                + COLUMNS
                + " FROM purchase_order"
                + " WHERE purchase_number = :number")
        .param("number", purchaseNumber)
        .query(PurchaseStore::map)
        .optional();
  }

  /** 同じ操作の行を押さえてから読む。 */
  Optional<PurchaseOrder> findForUpdate(String purchaseNumber) {
    return jdbc.sql(
            "/* purchasing.findForUpdate */ SELECT "
                + COLUMNS
                + " FROM purchase_order"
                + " WHERE purchase_number = :number FOR UPDATE")
        .param("number", purchaseNumber)
        .query(PurchaseStore::map)
        .optional();
  }

  Optional<PurchaseOrder> findBySubmissionKey(String key) {
    return jdbc.sql(
            "/* purchasing.findBySubmissionKey */ SELECT "
                + COLUMNS
                + " FROM purchase_order"
                + " WHERE submission_key = :key")
        .param("key", key)
        .query(PurchaseStore::map)
        .optional();
  }

  Optional<PurchaseOrder> findByReceiveSubmissionKey(String key) {
    return jdbc.sql(
            "/* purchasing.findByReceiveSubmissionKey */ SELECT "
                + COLUMNS
                + " FROM purchase_order WHERE receive_submission_key = :key")
        .param("key", key)
        .query(PurchaseStore::map)
        .optional();
  }

  /** 入荷予定日だけを変える。入荷待ちで版が同じときだけ変わり、変えた行の数を返す。 */
  int changeArrival(
      String purchaseNumber, int version, LocalDate expected, String staffId, Instant at) {
    return jdbc.sql(
            """
            /* purchasing.changeArrival */
            UPDATE purchase_order
               SET expected_arrival_date = :expected, version = version + 1,
                   updated_by = :by, updated_at = :at
             WHERE purchase_number = :number AND status = 'pending' AND version = :version
            """)
        .param("expected", expected)
        .param("by", staffId)
        .param("at", SqlTime.toSql(at))
        .param("number", purchaseNumber)
        .param("version", version)
        .update();
  }

  int cancel(String purchaseNumber, int version, String staffId, Instant at) {
    return jdbc.sql(
            """
            /* purchasing.cancel */
            UPDATE purchase_order
               SET status = 'cancelled', version = version + 1, updated_by = :by, updated_at = :at
             WHERE purchase_number = :number AND status = 'pending' AND version = :version
            """)
        .param("by", staffId)
        .param("at", SqlTime.toSql(at))
        .param("number", purchaseNumber)
        .param("version", version)
        .update();
  }

  /** 入荷を記録する。1 つの更新で、状態、入荷した日、本数、入荷分の番号、送信ごとの番号を書く。 */
  int receive(
      String purchaseNumber,
      int version,
      LocalDate receivedDate,
      int receivedQuantity,
      String lotId,
      @Nullable String receiveKey,
      String staffId,
      Instant at) {
    return jdbc.sql(
            """
            /* purchasing.receive */
            UPDATE purchase_order
               SET status = 'received', received_date = :receivedDate,
                   received_quantity = :quantity, lot_id = :lotId,
                   receive_submission_key = :key, version = version + 1,
                   updated_by = :by, updated_at = :at
             WHERE purchase_number = :number AND status = 'pending' AND version = :version
            """)
        .param("receivedDate", receivedDate)
        .param("quantity", receivedQuantity)
        .param("lotId", lotId)
        .param("key", receiveKey)
        .param("by", staffId)
        .param("at", SqlTime.toSql(at))
        .param("number", purchaseNumber)
        .param("version", version)
        .update();
  }

  /**
   * 一覧。発注番号の新しい順で、afterNumber より小さいものを limit 件まで読む。
   *
   * <p>入荷待ちと未入荷は、保存した状態が同じ入荷待ちを、入荷予定日が today より前かで分ける。
   */
  List<PurchaseOrder> list(
      StatusFilter filter, LocalDate today, @Nullable String afterNumber, int limit) {
    var where =
        switch (filter) {
          case ALL -> "TRUE";
          case OPEN -> "status = 'pending'";
          case PENDING -> "status = 'pending' AND expected_arrival_date >= :today";
          case OVERDUE -> "status = 'pending' AND expected_arrival_date < :today";
          case RECEIVED -> "status = 'received'";
          case CANCELLED -> "status = 'cancelled'";
        };
    var spec =
        jdbc.sql(
            "/* purchasing.list */ SELECT "
                + COLUMNS
                + " FROM purchase_order WHERE "
                + where
                + " AND (CAST(:after AS text) IS NULL OR purchase_number < CAST(:after AS text))"
                + " ORDER BY purchase_number DESC LIMIT :limit");
    return spec.param("after", afterNumber)
        .param("limit", limit)
        .param("today", today)
        .query(PurchaseStore::map)
        .list();
  }

  int countOverdue(LocalDate today) {
    return jdbc.sql(
            "/* purchasing.countOverdue */ SELECT count(*) FROM purchase_order"
                + " WHERE status = 'pending' AND expected_arrival_date < :today")
        .param("today", today)
        .query(Integer.class)
        .single();
  }

  int countArrivingOn(LocalDate today) {
    return jdbc.sql(
            "/* purchasing.countArrivingOn */ SELECT count(*) FROM purchase_order"
                + " WHERE status = 'pending' AND expected_arrival_date = :today")
        .param("today", today)
        .query(Integer.class)
        .single();
  }

  /** 未入荷を、入荷予定日の古い順、同じ日は発注番号の順に読む。 */
  List<PurchaseOrder> readOverdue(LocalDate today, int limit) {
    return jdbc.sql(
            "/* purchasing.readOverdue */ SELECT "
                + COLUMNS
                + " FROM purchase_order"
                + " WHERE status = 'pending' AND expected_arrival_date < :today"
                + " ORDER BY expected_arrival_date, purchase_number LIMIT :limit")
        .param("today", today)
        .param("limit", limit)
        .query(PurchaseStore::map)
        .list();
  }

  /** 同じ単品の入荷待ち（未入荷を含む）を、発注番号の順に読む。 */
  List<PurchaseOrder> openOrdersOf(String itemCode) {
    return jdbc.sql(
            "/* purchasing.openOrdersOf */ SELECT "
                + COLUMNS
                + " FROM purchase_order"
                + " WHERE item_code = :itemCode AND status = 'pending' ORDER BY purchase_number")
        .param("itemCode", itemCode)
        .query(PurchaseStore::map)
        .list();
  }

  /**
   * 次の発注番号の数を取る。数え場所を、表にある最大の番号より後ろへ進めてから 1 つ進める。
   *
   * <p>同時に取る処理は、数え場所の行の押さえで 1 つずつ並ぶ。
   */
  int nextNumber() {
    return jdbc.sql(
            """
            /* purchasing.nextNumber */
            UPDATE purchase_number_counter
               SET last_number = GREATEST(
                     last_number,
                     COALESCE((SELECT CAST(substr(purchase_number, 2) AS integer)
                                 FROM purchase_order
                                ORDER BY purchase_number DESC LIMIT 1), 0)) + 1
             WHERE id = 1
            RETURNING last_number
            """)
        .query(Integer.class)
        .single();
  }

  private static PurchaseOrder map(ResultSet row, int index) throws SQLException {
    return new PurchaseOrder(
        row.getString("purchase_number"),
        row.getString("item_code"),
        row.getString("supplier_id"),
        row.getString("supplier_name"),
        row.getString("supplier_contact"),
        row.getInt("purchase_unit"),
        row.getInt("required_quantity"),
        row.getInt("ordered_quantity"),
        row.getObject("ordered_date", LocalDate.class),
        row.getObject("expected_arrival_date", LocalDate.class),
        row.getString("status"),
        row.getObject("received_date", LocalDate.class),
        row.getObject("received_quantity", Integer.class),
        row.getString("lot_id"),
        row.getString("submission_key"),
        row.getString("receive_submission_key"),
        row.getInt("version"),
        row.getString("created_by"),
        row.getString("updated_by"),
        SqlTime.required(row, "updated_at"));
  }
}
