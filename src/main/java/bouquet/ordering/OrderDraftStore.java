package bouquet.ordering;

import bouquet.shared.database.SqlTime;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** 下書きの読み書き。 */
@Repository
class OrderDraftStore {
  private final JdbcClient jdbc;

  OrderDraftStore(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  /** 得意先の下書きを、全部置き換える。1 つの文で行う。 */
  void upsert(String customerId, OrderDraft draft, Instant now) {
    jdbc.sql(
            """
            /* ordering.upsertDraft */
            INSERT INTO order_draft
              (customer_id, product_code, delivery_date, recipient_name, recipient_address,
               recipient_phone, sender_name, message, updated_at)
            VALUES (:customerId, :productCode, :deliveryDate, :name, :address, :phone, :sender,
                    :message, :now)
            ON CONFLICT (customer_id) DO UPDATE SET
              product_code = EXCLUDED.product_code, delivery_date = EXCLUDED.delivery_date,
              recipient_name = EXCLUDED.recipient_name,
              recipient_address = EXCLUDED.recipient_address,
              recipient_phone = EXCLUDED.recipient_phone, sender_name = EXCLUDED.sender_name,
              message = EXCLUDED.message, updated_at = EXCLUDED.updated_at
            """)
        .param("customerId", customerId)
        .param("productCode", draft.productCode(), java.sql.Types.VARCHAR)
        .param("deliveryDate", draft.deliveryDate(), java.sql.Types.DATE)
        .param("name", draft.recipientName())
        .param("address", draft.recipientAddress())
        .param("phone", draft.recipientPhone())
        .param("sender", draft.senderName())
        .param("message", draft.message())
        .param("now", SqlTime.toSql(now))
        .update();
  }

  Optional<OrderDraft> find(String customerId) {
    return jdbc.sql("/* ordering.findDraft */ SELECT * FROM order_draft WHERE customer_id = :id")
        .param("id", customerId)
        .query((row, n) ->
            new OrderDraft(
                row.getString("product_code"),
                row.getObject("delivery_date", LocalDate.class),
                nullToEmpty(row.getString("recipient_name")),
                nullToEmpty(row.getString("recipient_address")),
                nullToEmpty(row.getString("recipient_phone")),
                nullToEmpty(row.getString("sender_name")),
                nullToEmpty(row.getString("message")),
                SqlTime.required(row, "updated_at")))
        .optional();
  }

  /** 下書きを消す。更新した時刻が、読んだときのものと同じ場合だけ消せるようにもできる。 */
  int delete(String customerId) {
    return jdbc.sql("/* ordering.deleteDraft */ DELETE FROM order_draft WHERE customer_id = :id")
        .param("id", customerId)
        .update();
  }

  /** 期限切れの下書きを、件数を区切って消す。ほかが押さえている行は飛ばす。 */
  int purge(Instant updatedBefore, int limit) {
    return jdbc.sql(
            """
            /* ordering.purgeDrafts */
            DELETE FROM order_draft WHERE customer_id IN (
              SELECT customer_id FROM order_draft WHERE updated_at <= :before
              ORDER BY updated_at LIMIT :limit FOR UPDATE SKIP LOCKED)
            """)
        .param("before", SqlTime.toSql(updatedBefore))
        .param("limit", limit)
        .update();
  }

  private static String nullToEmpty(String value) {
    return value == null ? "" : value;
  }
}
