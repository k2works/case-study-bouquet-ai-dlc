package com.bouquet.ordering.internal;

import com.bouquet.ordering.parts.ErasureTarget;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** 個人情報を消すときの、受注の表の読み書きです（BR33）。 */
@Repository
class ErasureStore {

  /** 消した後の文言です（entities.md の erasedValues）。 */
  private static final String ERASED = "消去済み";

  private final JdbcClient jdbc;

  ErasureStore(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  /** 出荷日が today 以降の受注済の注文番号を、小さい順に返します。 */
  List<Long> openOrdersOf(long customerId, LocalDate today) {
    return jdbc.sql(
            """
            select order_number from ordering.customer_order
            where customer_id = :id and status = 'ACCEPTED' and shipping_date >= :today
            order by order_number
            """)
        .param("id", customerId)
        .param("today", today)
        .query(Long.class)
        .list();
  }

  /** 会員の全受注の個人情報を、1 回の命令で置き換え、注文番号を小さい順に返します。メッセージは、あるものだけ置き換えます。 */
  List<Long> eraseOrdersOf(long customerId) {
    List<Long> numbers =
        jdbc.sql(
                """
                update ordering.customer_order
                set orderer_name = :erased, orderer_phone = :erased,
                    recipient_name = :erased, recipient_address = :erased,
                    recipient_phone = :erased,
                    message = case when message is null then null else :erased end
                where customer_id = :id
                returning order_number
                """)
            .param("erased", ERASED)
            .param("id", customerId)
            .query(Long.class)
            .list();
    return numbers.stream().sorted().toList();
  }

  /** 受注の行を更新用にロックして、消してよいかの判断に要る値を読みます。 */
  Optional<OrderRow> lockOrder(long orderNumber) {
    return jdbc.sql(
            "select channel, status, shipping_date from ordering.customer_order"
                + " where order_number = :n for update")
        .param("n", orderNumber)
        .query((row, i) ->
            new OrderRow(
                row.getString("channel"),
                row.getString("status"),
                row.getObject("shipping_date", LocalDate.class)))
        .optional();
  }

  void eraseOrder(long orderNumber, ErasureTarget target) {
    String orderer = "orderer_name = :erased, orderer_phone = :erased";
    String recipient =
        "recipient_name = :erased, recipient_address = :erased, recipient_phone = :erased,"
            + " message = case when message is null then null else :erased end";
    String assignments =
        switch (target) {
          case ORDERER -> orderer;
          case RECIPIENT -> recipient;
          case BOTH -> orderer + ", " + recipient;
        };
    jdbc.sql("update ordering.customer_order set " + assignments + " where order_number = :n")
        .param("erased", ERASED)
        .param("n", orderNumber)
        .update();
  }

  /**
   * 消えていない場所を、1 回の命令で探します。numbers の受注と、customerId の会員の全受注が対象です。
   *
   * @return 注文番号ごとの、消えていない項目の旗
   */
  List<Remaining> remainingOf(List<Long> numbers, Long customerId) {
    return jdbc.sql(
            """
            select order_number,
              orderer_name <> :erased as orderer_name,
              orderer_phone <> :erased as orderer_phone,
              recipient_name <> :erased as recipient_name,
              recipient_address <> :erased as recipient_address,
              recipient_phone <> :erased as recipient_phone,
              coalesce(message <> :erased, false) as message
            from ordering.customer_order
            where order_number in (:numbers) or customer_id = :customerId
            order by order_number
            """)
        .param("erased", ERASED)
        .param("numbers", numbers.isEmpty() ? List.of(0L) : numbers)
        .param("customerId", customerId)
        .query((row, i) ->
            new Remaining(
                row.getLong("order_number"),
                row.getBoolean("orderer_name"),
                row.getBoolean("orderer_phone"),
                row.getBoolean("recipient_name"),
                row.getBoolean("recipient_address"),
                row.getBoolean("recipient_phone"),
                row.getBoolean("message")))
        .list();
  }

  /** 消してよいかの判断に使う、受注の値です。 */
  record OrderRow(String channel, String status, LocalDate shippingDate) {

    boolean isOpen(LocalDate today) {
      return "ACCEPTED".equals(status) && !shippingDate.isBefore(today);
    }
  }

  /** 消えていない項目の旗です。値そのものは持ちません。 */
  record Remaining(
      long orderNumber,
      boolean ordererName,
      boolean ordererPhone,
      boolean recipientName,
      boolean recipientAddress,
      boolean recipientPhone,
      boolean message) {}
}
