package com.example.bouquet.ordering.infrastructure;

import com.example.bouquet.ordering.domain.Customer;
import com.example.bouquet.ordering.domain.FoundOrder;
import com.example.bouquet.ordering.domain.ListedOrder;
import com.example.bouquet.ordering.domain.MaterialDemand;
import com.example.bouquet.ordering.domain.OfferedBouquet;
import com.example.bouquet.ordering.domain.Order;
import com.example.bouquet.ordering.domain.OrderNumber;
import com.example.bouquet.ordering.domain.OrderRepository;
import com.example.bouquet.ordering.domain.OrderSearch;
import com.example.bouquet.ordering.domain.OrderState;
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

  // 受注番号は文字なので、桁の数、文字の順に比べて、数の順にする（A-9999 の次が A-10000）。PD23 の並び

  /** 今日以降の並び。出荷日の近い順。 */
  private static final String NEAREST_FIRST =
      "shipping_date, ordered_at, LENGTH(order_number), order_number";

  /** 過去の並び。出荷日の新しい順。同じ出荷日は今日以降と同じ。 */
  private static final String NEWEST_FIRST =
      "shipping_date DESC, ordered_at, LENGTH(order_number), order_number";

  /** 受注 1 件を作るのに読む列。探し方の条件を後ろに付ける。 */
  private static final String ORDER_COLUMNS =
      """
      SELECT order_number, submission_key, channel, ordered_at, delivery_date,
             recipient_name, recipient_address, recipient_phone, message,
             customer_name, customer_phone, customer_email, bouquet_id, bouquet_name, price,
             status, cancelled_at
        FROM orders
      """;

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
        .sql(ORDER_COLUMNS + " WHERE submission_key = :submissionKey")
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
  public List<ListedOrder> findPage(OrderSearch search) {
    // ページがなければ、上限なしで先頭から読む（CT5 の全件）
    return client
        .sql(
            """
            SELECT order_number, ordered_at, bouquet_name, shipping_date, delivery_date,
                   recipient_name, channel, status
              FROM orders
             WHERE shipping_date >= :first AND shipping_date < :end
             ORDER BY %s
             LIMIT :limit OFFSET :offset
            """
                .formatted(search.newestFirst() ? NEWEST_FIRST : NEAREST_FIRST))
        .param("first", search.first())
        .param("end", search.end())
        .param("limit", search.limit().orElse(Integer.MAX_VALUE))
        .param("offset", search.offset())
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
  public int count(OrderSearch search) {
    return client
        .sql("SELECT COUNT(*) FROM orders WHERE shipping_date >= :first AND shipping_date < :end")
        .param("first", search.first())
        .param("end", search.end())
        .query(Integer.class)
        .single();
  }

  @Override
  public List<LocalDate> shippingDates(OrderSearch search) {
    return client
        .sql(
            """
            SELECT DISTINCT shipping_date
              FROM orders
             WHERE shipping_date >= :first AND shipping_date < :end
             ORDER BY shipping_date %s
            """
                .formatted(search.newestFirst() ? "DESC" : "ASC"))
        .param("first", search.scopeFirst())
        .param("end", search.scopeEnd())
        .query(LocalDate.class)
        .list();
  }

  @Override
  public Optional<FoundOrder> find(OrderNumber number) {
    return client
        .sql(ORDER_COLUMNS + " WHERE order_number = :orderNumber")
        .param("orderNumber", number.text())
        .query((row, found) ->
            new FoundOrder(
                toOrder(row),
                row.getString("status"),
                Optional.ofNullable(row.getObject("cancelled_at", OffsetDateTime.class))))
        .optional();
  }

  /** 1 つの文で、状態を確かめてから変える。ほかの取り消しと重なっても、変えるのは 1 回だけ（RD65、RD70）。 */
  @Override
  public int cancel(OrderNumber number, LocalDate today, OffsetDateTime cancelledAt) {
    return client
        .sql(
            """
            UPDATE orders SET status = 'cancelled', cancelled_at = :cancelledAt
             WHERE order_number = :orderNumber AND status = 'accepted' AND shipping_date > :today
            """)
        .param("cancelledAt", cancelledAt)
        .param("orderNumber", number.text())
        .param("today", today)
        .update();
  }

  @Override
  public Optional<OrderState> findState(OrderNumber number) {
    return client
        .sql("SELECT status, shipping_date FROM orders WHERE order_number = :orderNumber")
        .param("orderNumber", number.text())
        .query((row, found) ->
            new OrderState(
                row.getString("status"), row.getObject("shipping_date", LocalDate.class)))
        .optional();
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

  @Override
  public int countUsingBouquet(String bouquetId) {
    return client
        .sql("SELECT COUNT(*) FROM orders WHERE bouquet_id = :bouquetId")
        .param("bouquetId", bouquetId)
        .query(Integer.class)
        .single();
  }

  @Override
  public int countUsingMaterial(String materialId) {
    return client
        .sql("SELECT COUNT(*) FROM required_material WHERE material_id = :materialId")
        .param("materialId", materialId)
        .query(Integer.class)
        .single();
  }

  private static String nullIfEmpty(String text) {
    return text.isEmpty() ? null : text;
  }
}
