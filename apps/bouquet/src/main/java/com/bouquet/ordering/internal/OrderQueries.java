package com.bouquet.ordering.internal;

import com.bouquet.ordering.parts.OutboundDay;
import com.bouquet.ordering.screen.OrderDetail;
import com.bouquet.ordering.screen.OrderListRow;
import com.bouquet.ordering.screen.OrderNumber;
import com.bouquet.ordering.screen.OrderStatus;
import com.bouquet.ordering.screen.OwnOrder;
import com.bouquet.ordering.screen.Recipient;
import com.bouquet.shared.JapanClock;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** 受注の一覧、詳細、出庫予定の読み取りです（NFR1.17、NFR1.21）。 */
@Repository
class OrderQueries {

  private final JdbcClient jdbc;

  OrderQueries(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  /** 条件に合う受注の件数です。 */
  int count(OrderCondition condition) {
    Where where = Where.of(condition);
    return where
        .bind(jdbc.sql("select count(*) from ordering.customer_order" + where.text()))
        .query(Integer.class)
        .single();
  }

  /** 出荷日、注文番号の順で、1 ページ分を 1 回で読みます（BR19.1）。 */
  List<OrderListRow> page(OrderCondition condition, int limit, int offset) {
    Where where = Where.of(condition);
    return where
        .bind(
            jdbc.sql(
                """
                select order_number, channel, orderer_name, bouquet_name, recipient_name,
                  shipping_date, delivery_date, status
                from ordering.customer_order
                """
                    + where.text()
                    + " order by shipping_date, order_number limit "
                    + limit
                    + " offset "
                    + offset))
        .query(OrderQueries::listRow)
        .list();
  }

  /** 受注と構成を、2 回で読みます。 */
  Optional<OrderDetail> detail(long orderNumber) {
    List<OrderDetail.Line> composition =
        jdbc.sql(
                """
                select item_name, quantity from ordering.customer_order_component
                where order_number = ? order by line_no
                """)
            .param(orderNumber)
            .query((row, i) ->
                new OrderDetail.Line(row.getString("item_name"), row.getInt("quantity")))
            .list();
    return jdbc.sql(
            """
            select order_number, channel, status, received_at, orderer_name, orderer_phone,
              bouquet_name, price, delivery_date, shipping_date, recipient_name,
              recipient_address, recipient_phone, message, cancelled_at, cancelled_by_name
            from ordering.customer_order where order_number = ?
            """)
        .param(orderNumber)
        .query((row, i) -> detailRow(row, composition))
        .optional();
  }

  /** 得意先に返す形で、受注を読みます。持ち主の確かめに使う項目も一緒に返します。 */
  Optional<OwnRow> own(long orderNumber) {
    return jdbc.sql(
            """
            select customer_id, channel, order_number, bouquet_name, price, delivery_date,
              recipient_name, recipient_address, recipient_phone, message, status, cancelled_at
            from ordering.customer_order where order_number = ?
            """)
        .param(orderNumber)
        .query(OrderQueries::ownRow)
        .optional();
  }

  /** 取り消していない受注の、ある単品の数量を、出荷日ごとに合計します（両端を含む。契約 C5）。 */
  List<OutboundDay> outbound(long itemId, LocalDate from, LocalDate to) {
    return jdbc.sql(
            """
            select o.shipping_date, sum(c.quantity)::int as quantity
            from ordering.customer_order o
              join ordering.customer_order_component c on c.order_number = o.order_number
            where c.item_id = ? and o.status <> 'CANCELLED' and o.shipping_date between ? and ?
            group by o.shipping_date order by o.shipping_date
            """)
        .param(itemId)
        .param(from)
        .param(to)
        .query((row, i) ->
            new OutboundDay(
                row.getObject("shipping_date", LocalDate.class), row.getInt("quantity")))
        .list();
  }

  private static OrderListRow listRow(ResultSet row, int rowNumber) throws SQLException {
    return new OrderListRow(
        new OrderNumber(row.getLong("order_number")),
        OrderChannel.valueOf(row.getString("channel")).label(),
        row.getString("orderer_name"),
        row.getString("bouquet_name"),
        row.getString("recipient_name"),
        row.getObject("shipping_date", LocalDate.class),
        row.getObject("delivery_date", LocalDate.class),
        OrderStatus.valueOf(row.getString("status")));
  }

  private static OwnRow ownRow(ResultSet row, int rowNumber) throws SQLException {
    long customerId = row.getLong("customer_id");
    Long owner = row.wasNull() ? null : customerId;
    OffsetDateTime cancelledAt = row.getObject("cancelled_at", OffsetDateTime.class);
    return new OwnRow(
        owner,
        OrderChannel.valueOf(row.getString("channel")),
        new OwnOrder(
            new OrderNumber(row.getLong("order_number")),
            row.getString("bouquet_name"),
            row.getInt("price"),
            row.getObject("delivery_date", LocalDate.class),
            new Recipient(
                row.getString("recipient_name"),
                row.getString("recipient_address"),
                row.getString("recipient_phone")),
            row.getString("message"),
            OrderStatus.valueOf(row.getString("status")),
            cancelledAt == null ? null : JapanClock.dateOf(cancelledAt)));
  }

  private static OrderDetail detailRow(ResultSet row, List<OrderDetail.Line> composition)
      throws SQLException {
    return new OrderDetail(
        new OrderNumber(row.getLong("order_number")),
        OrderChannel.valueOf(row.getString("channel")).label(),
        OrderStatus.valueOf(row.getString("status")),
        row.getObject("received_at", OffsetDateTime.class),
        row.getString("orderer_name"),
        row.getString("orderer_phone"),
        row.getString("bouquet_name"),
        row.getInt("price"),
        composition,
        row.getObject("delivery_date", LocalDate.class),
        row.getObject("shipping_date", LocalDate.class),
        new Recipient(
            row.getString("recipient_name"),
            row.getString("recipient_address"),
            row.getString("recipient_phone")),
        row.getString("message"),
        row.getObject("cancelled_at", OffsetDateTime.class),
        row.getString("cancelled_by_name"),
        false,
        null);
  }

  /** 得意先に返す受注と、持ち主の確かめに使う項目です。 */
  record OwnRow(Long customerId, OrderChannel channel, OwnOrder view) {}

  /** 条件の文と、その値です。値は文に埋め込まず、あとから結びます。 */
  private record Where(String text, List<Object> values) {

    static Where of(OrderCondition condition) {
      List<String> parts = new ArrayList<>();
      List<Object> values = new ArrayList<>();
      if (condition.deliveryDate() != null) {
        parts.add("delivery_date = ?");
        values.add(condition.deliveryDate());
      }
      if (condition.shippingDate() != null) {
        parts.add("shipping_date = ?");
        values.add(condition.shippingDate());
      }
      if (condition.status() != null) {
        parts.add("status = ?");
        values.add(condition.status().name());
      }
      return new Where(parts.isEmpty() ? "" : " where " + String.join(" and ", parts), values);
    }

    JdbcClient.StatementSpec bind(JdbcClient.StatementSpec statement) {
      JdbcClient.StatementSpec bound = statement;
      for (Object value : values) {
        bound = bound.param(value);
      }
      return bound;
    }
  }
}
