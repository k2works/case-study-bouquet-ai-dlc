package com.bouquet.ordering.internal;

import com.bouquet.ordering.screen.OrderStatus;
import java.sql.Types;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * 受注の確定と取り消しの書き込みです（BR18.2、BR21.1）。
 *
 * <p>どちらも、1 つの命令で決めます。先に読んで確かめてから書くことはしません（NFR8.25、NFR8.26）。
 */
@Repository
class OrderWrites {

  private final JdbcClient jdbc;

  OrderWrites(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  /**
   * 受注と構成を書きます。呼ぶ側の取引の中で動かします。
   *
   * <p>同じ確定用の番号の受注がすでにあれば、何も書かず、その注文番号を返します。
   */
  Placed place(CustomerOrder order) {
    Optional<Long> inserted =
        jdbc.sql(
                """
                insert into ordering.customer_order (
                  order_number, channel, status, received_at, submission_key, customer_id,
                  orderer_name, orderer_phone, bouquet_id, bouquet_name, price, delivery_date,
                  shipping_date, recipient_name, recipient_address, recipient_phone, message)
                values (nextval('ordering.order_number_seq'), :channel, :status, :receivedAt,
                  :submissionKey, :customerId, :ordererName, :ordererPhone, :bouquetId,
                  :bouquetName, :price, :deliveryDate, :shippingDate, :recipientName,
                  :recipientAddress, :recipientPhone, :message)
                on conflict (submission_key) do nothing
                returning order_number
                """)
            .param("channel", order.channel().name())
            .param("status", order.status().name())
            .param("receivedAt", order.receivedAt())
            .param("submissionKey", order.submissionKey())
            .param("customerId", order.customerId(), Types.BIGINT)
            .param("ordererName", order.ordererName())
            .param("ordererPhone", order.ordererPhone())
            .param("bouquetId", order.bouquetId())
            .param("bouquetName", order.bouquetName())
            .param("price", order.price())
            .param("deliveryDate", order.deliveryDate())
            .param("shippingDate", order.shippingDate())
            .param("recipientName", order.recipientName())
            .param("recipientAddress", order.recipientAddress())
            .param("recipientPhone", order.recipientPhone())
            .param("message", order.message(), Types.VARCHAR)
            .query(Long.class)
            .optional();
    if (inserted.isEmpty()) {
      long first =
          findBySubmissionKey(order.submissionKey())
              .orElseThrow(() -> new IllegalStateException("重なった番号の受注が見つかりません"))
              .orderNumber();
      return new Placed(first, false);
    }
    writeComposition(inserted.get(), order.composition());
    return new Placed(inserted.get(), true);
  }

  Optional<SubmittedOrder> findBySubmissionKey(String submissionKey) {
    return jdbc.sql(
            "select order_number, customer_id, channel from ordering.customer_order"
                + " where submission_key = ?")
        .param(submissionKey)
        .query((row, i) -> {
          long customerId = row.getLong("customer_id");
          return new SubmittedOrder(
              row.getLong("order_number"),
              row.wasNull() ? null : customerId,
              OrderChannel.valueOf(row.getString("channel")));
        })
        .optional();
  }

  /**
   * 出荷日の前日までの受注済の受注だけを、取消にします。
   *
   * @return 取り消した行の数。0 なら、何も書いていません
   */
  int cancel(long orderNumber, OffsetDateTime at, long staffId, String staffName, LocalDate today) {
    return jdbc.sql(
            """
            update ordering.customer_order
            set status = 'CANCELLED', cancelled_at = ?, cancelled_by_staff_id = ?,
              cancelled_by_name = ?
            where order_number = ? and status = 'ACCEPTED' and shipping_date > ?
            """)
        .param(at)
        .param(staffId)
        .param(staffName)
        .param(orderNumber)
        .param(today)
        .update();
  }

  /** 取り消せなかったときに、理由を決めるための今の状態です。 */
  Optional<State> stateOf(long orderNumber) {
    return jdbc.sql(
            "select status, shipping_date from ordering.customer_order where order_number = ?")
        .param(orderNumber)
        .query((row, i) ->
            new State(
                OrderStatus.valueOf(row.getString("status")),
                row.getObject("shipping_date", LocalDate.class)))
        .optional();
  }

  private void writeComposition(long orderNumber, List<CustomerOrderComponent> composition) {
    for (int line = 0; line < composition.size(); line++) {
      CustomerOrderComponent component = composition.get(line);
      jdbc.sql(
              """
              insert into ordering.customer_order_component
                (order_number, line_no, item_id, item_name, quantity)
              values (?, ?, ?, ?, ?)
              """)
          .param(orderNumber)
          .param(line)
          .param(component.itemId())
          .param(component.itemName())
          .param(component.quantity())
          .update();
    }
  }

  /**
   * 書いた結果です。
   *
   * @param created 今回の呼び出しで作ったか。同じ番号の受注がすでにあれば false
   */
  record Placed(long orderNumber, boolean created) {}

  /** 確定用の番号から見つけた受注です。 */
  record SubmittedOrder(long orderNumber, Long customerId, OrderChannel channel) {}

  /** 受注の今の状態です。 */
  record State(OrderStatus status, LocalDate shippingDate) {}
}
