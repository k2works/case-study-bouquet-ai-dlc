package com.bouquet.ordering.internal;

import com.bouquet.ordering.screen.OrderListRow;
import com.bouquet.ordering.screen.OrderNumber;
import com.bouquet.ordering.screen.OrderStatus;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.Repository;
import org.springframework.jdbc.core.RowMapper;

/** 受注の読み書きです。 */
interface CustomerOrderRepository extends Repository<CustomerOrder, Long> {

  CustomerOrder save(CustomerOrder order);

  Optional<CustomerOrder> findById(long orderNumber);

  long count();

  /** すべての受注を、一覧に出す項目だけ、注文番号の順に 1 回で読みます（BR4.9、NFR1.4）。 */
  @Query(
      value =
          """
          select order_number, channel, orderer_name, bouquet_name, recipient_name, shipping_date,
            delivery_date, status
          from ordering.customer_order order by order_number
          """,
      rowMapperClass = ListRowMapper.class)
  List<OrderListRow> findListRows();

  /** 受注一覧の 1 行を作ります。 */
  final class ListRowMapper implements RowMapper<OrderListRow> {

    @Override
    public OrderListRow mapRow(ResultSet row, int rowNumber) throws SQLException {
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
  }
}
