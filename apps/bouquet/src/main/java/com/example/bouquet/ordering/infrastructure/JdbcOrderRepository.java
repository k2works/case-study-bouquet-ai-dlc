package com.example.bouquet.ordering.infrastructure;

import com.example.bouquet.ordering.domain.Customer;
import com.example.bouquet.ordering.domain.ListedOrder;
import com.example.bouquet.ordering.domain.MaterialDemand;
import com.example.bouquet.ordering.domain.OfferedBouquet;
import com.example.bouquet.ordering.domain.Order;
import com.example.bouquet.ordering.domain.OrderNumber;
import com.example.bouquet.ordering.domain.OrderRepository;
import com.example.bouquet.ordering.domain.Recipient;
import com.example.bouquet.ordering.domain.RequiredMaterial;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** 受注を H2 の表に保存する。 */
@Repository
public class JdbcOrderRepository implements OrderRepository {

  private final JdbcClient client;

  /** 保存先とのつなぎを受け取る。 */
  public JdbcOrderRepository(JdbcClient client) {
    this.client = client;
  }

  @Override
  public OrderNumber lockLastNumber() {
    return new OrderNumber(
        client
            .sql("SELECT last_number FROM order_number_counter FOR UPDATE")
            .query(Integer.class)
            .single());
  }

  @Override
  public Optional<Order> findBySubmissionKey(String submissionKey) {
    return client
        .sql(
            """
            SELECT order_number, submission_key, channel, ordered_at, delivery_date,
                   recipient_name, recipient_address, recipient_phone, message,
                   customer_name, customer_phone, customer_email, bouquet_id, bouquet_name, price
              FROM orders
             WHERE submission_key = :submissionKey
            """)
        .param("submissionKey", submissionKey)
        .query((row, number) -> toOrder(row))
        .optional();
  }

  private Order toOrder(ResultSet row) throws SQLException {
    String orderNumber = row.getString("order_number");
    return new Order(
        OrderNumber.of(orderNumber),
        row.getString("submission_key"),
        row.getString("channel"),
        row.getObject("ordered_at", OffsetDateTime.class),
        row.getObject("delivery_date", LocalDate.class),
        new OfferedBouquet(
            row.getString("bouquet_id"),
            row.getString("bouquet_name"),
            row.getInt("price"),
            requiredMaterials(orderNumber)),
        new Recipient(
            row.getString("recipient_name"),
            row.getString("recipient_address"),
            row.getString("recipient_phone")),
        Objects.requireNonNullElse(row.getString("message"), ""),
        new Customer(
            row.getString("customer_name"),
            row.getString("customer_phone"),
            Objects.requireNonNullElse(row.getString("customer_email"), "")));
  }

  private List<RequiredMaterial> requiredMaterials(String orderNumber) {
    return client
        .sql(
            """
            SELECT material_id, quantity
              FROM required_material
             WHERE order_number = :orderNumber
             ORDER BY material_id
            """)
        .param("orderNumber", orderNumber)
        .query((row, number) ->
            new RequiredMaterial(row.getString("material_id"), row.getInt("quantity")))
        .list();
  }

  @Override
  public void add(Order order) {
    client
        .sql("UPDATE order_number_counter SET last_number = :number")
        .param("number", order.number().value())
        .update();
    addOrder(order);
    order.bouquet().materials().forEach(material -> addMaterial(order.number(), material));
  }

  /** 受け付けたばかりの受注を足す。取り消した日時は、まだない。 */
  private void addOrder(Order order) {
    client
        .sql(
            """
            INSERT INTO orders (
              order_number, submission_key, channel, ordered_at, delivery_date, shipping_date,
              recipient_name, recipient_address, recipient_phone, message,
              customer_name, customer_phone, customer_email, bouquet_id, bouquet_name, price, status)
            VALUES (
              :orderNumber, :submissionKey, :channel, :orderedAt, :deliveryDate, :shippingDate,
              :recipientName, :recipientAddress, :recipientPhone, :message,
              :customerName, :customerPhone, :customerEmail, :bouquetId, :bouquetName, :price,
              'accepted')
            """)
        .param("orderNumber", order.number().text())
        .param("submissionKey", order.submissionKey())
        .param("channel", order.channel())
        .param("orderedAt", order.orderedAt())
        .param("deliveryDate", order.deliveryDate())
        .param("shippingDate", order.shippingDate())
        .param("recipientName", order.recipient().name())
        .param("recipientAddress", order.recipient().address())
        .param("recipientPhone", order.recipient().phone())
        .param("message", nullIfEmpty(order.message()))
        .param("customerName", order.customer().name())
        .param("customerPhone", order.customer().phone())
        .param("customerEmail", nullIfEmpty(order.customer().email()))
        .param("bouquetId", order.bouquet().bouquetId())
        .param("bouquetName", order.bouquet().name())
        .param("price", order.bouquet().price())
        .update();
  }

  private void addMaterial(OrderNumber number, RequiredMaterial material) {
    client
        .sql(
            """
            INSERT INTO required_material (order_number, material_id, quantity)
            VALUES (:orderNumber, :materialId, :quantity)
            """)
        .param("orderNumber", number.text())
        .param("materialId", material.materialId())
        .param("quantity", material.quantity())
        .update();
  }

  @Override
  public List<ListedOrder> findShippingFrom(LocalDate first) {
    // 受注番号は文字なので、桁の数、文字の順に比べて、数の順にする（A-9999 の次が A-10000）
    return client
        .sql(
            """
            SELECT order_number, ordered_at, bouquet_name, shipping_date, delivery_date,
                   recipient_name, channel, status
              FROM orders
             WHERE shipping_date >= :first
             ORDER BY shipping_date, ordered_at, LENGTH(order_number), order_number
            """)
        .param("first", first)
        .query((row, number) ->
            new ListedOrder(
                OrderNumber.of(row.getString("order_number")),
                row.getObject("ordered_at", OffsetDateTime.class),
                row.getString("bouquet_name"),
                row.getObject("shipping_date", LocalDate.class),
                row.getObject("delivery_date", LocalDate.class),
                row.getString("recipient_name"),
                row.getString("channel"),
                row.getString("status")))
        .list();
  }

  @Override
  public List<MaterialDemand> sumDemand(LocalDate from, LocalDate to) {
    return client
        .sql(
            """
            SELECT m.material_id, o.shipping_date, SUM(m.quantity) AS quantity
              FROM orders o
              JOIN required_material m ON m.order_number = o.order_number
             WHERE o.shipping_date BETWEEN :from AND :to
               AND o.status <> 'cancelled'
             GROUP BY m.material_id, o.shipping_date
            """)
        .param("from", from)
        .param("to", to)
        .query((row, number) ->
            new MaterialDemand(
                row.getString("material_id"),
                row.getObject("shipping_date", LocalDate.class),
                row.getLong("quantity")))
        .list();
  }

  private static String nullIfEmpty(String text) {
    return text.isEmpty() ? null : text;
  }
}
