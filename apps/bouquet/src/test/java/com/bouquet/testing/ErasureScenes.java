package com.bouquet.testing;

import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;

/** 個人情報を消すテストの、受注と会員を、表に直接入れます。氏名、電話番号、住所、メッセージは、例用の値だけです。 */
public final class ErasureScenes {

  public static final String ORDERER = "例 太郎";
  public static final String RECIPIENT = "例 花子";
  public static final String ADDRESS = "東京都例区例町 1-2-3";
  public static final String PHONE = "000-0000-0001";
  public static final String MESSAGE = "おめでとう";

  private final JdbcTemplate jdbc;

  public ErasureScenes(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  /** 会員の受注を 1 件入れ、注文番号を返します。取り消しなら、取り消しの 3 項目も入れます。 */
  public long webOrder(long customerId, String status, LocalDate shippingDate, String message) {
    return order("WEB", customerId, status, shippingDate, message);
  }

  /** 電話の受注（会員なし）を 1 件入れ、注文番号を返します。 */
  public long phoneOrder(String status, LocalDate shippingDate, String message) {
    return order("PHONE", null, status, shippingDate, message);
  }

  private long order(
      String channel, Long customerId, String status, LocalDate shippingDate, String message) {
    boolean cancelled = status.equals("CANCELLED");
    Long number =
        jdbc.queryForObject(
            """
            insert into ordering.customer_order (
              order_number, channel, status, received_at, submission_key, customer_id,
              orderer_name, orderer_phone, bouquet_id, bouquet_name, price, delivery_date,
              shipping_date, recipient_name, recipient_address, recipient_phone, message,
              cancelled_at, cancelled_by_staff_id, cancelled_by_name)
            values (nextval('ordering.order_number_seq'), ?, ?, '2026-12-01T10:00:00+09:00',
              'key-' || gen_random_uuid(), ?, ?, ?, 1, '記念日のバラ', 5000, ?::date + 1, ?,
              ?, ?, ?, ?,
              case when ? then timestamptz '2026-12-02T10:00:00+09:00' end,
              case when ? then 1::bigint end,
              case when ? then '例 受子' end)
            returning order_number
            """,
            Long.class,
            channel,
            status,
            customerId,
            ORDERER,
            PHONE,
            shippingDate,
            shippingDate,
            RECIPIENT,
            ADDRESS,
            PHONE,
            message,
            cancelled,
            cancelled,
            cancelled);
    jdbc.update(
        "insert into ordering.customer_order_component"
            + " (order_number, line_no, item_id, item_name, quantity) values (?, 0, 1, '赤バラ', 10)",
        number);
    return number;
  }

  /** 会員の、出荷日が過ぎた受注済の受注を、決まった件数だけ 1 回の命令で入れます。 */
  public void pastOrders(long customerId, int count) {
    jdbc.update(
        """
        insert into ordering.customer_order (
          order_number, channel, status, received_at, submission_key, customer_id,
          orderer_name, orderer_phone, bouquet_id, bouquet_name, price, delivery_date,
          shipping_date, recipient_name, recipient_address, recipient_phone, message)
        select number, 'WEB', 'ACCEPTED', '2026-12-01T10:00:00+09:00', 'bulk-' || number, ?,
          ?, ?, 1, '記念日のバラ', 5000, date '2026-12-10', date '2026-12-09', ?, ?, ?, ?
        from (select nextval('ordering.order_number_seq') as number
              from generate_series(1, ?)) numbered
        """,
        customerId,
        ORDERER,
        PHONE,
        RECIPIENT,
        ADDRESS,
        PHONE,
        MESSAGE,
        count);
    jdbc.update(
        """
        insert into ordering.customer_order_component
          (order_number, line_no, item_id, item_name, quantity)
        select order_number, 0, 1, '赤バラ', 10 from ordering.customer_order o
        where not exists (select 1 from ordering.customer_order_component c
                          where c.order_number = o.order_number)
        """);
  }

  /** 消しても変わらない項目と、消す項目を除いた、受注の行を並べた文字です。消す前と後を比べるために使います。 */
  public List<String> keptFields() {
    return jdbc.queryForList(
        """
        select order_number || '/' || channel || '/' || status || '/' || received_at || '/'
          || submission_key || '/' || coalesce(customer_id::text, '-') || '/' || bouquet_id || '/'
          || bouquet_name || '/' || price || '/' || delivery_date || '/' || shipping_date || '/'
          || coalesce(cancelled_at::text, '-') || '/' || coalesce(cancelled_by_staff_id::text, '-')
          || '/' || coalesce(cancelled_by_name, '-') || '/'
          || (select string_agg(item_id || ':' || item_name || ':' || quantity, ',' order by line_no)
              from ordering.customer_order_component c where c.order_number = o.order_number)
        from ordering.customer_order o order by order_number
        """,
        String.class);
  }

  /** 受注の行を、すべての項目を含めて並べた文字です。何も変わっていないことを確かめるために使います。 */
  public List<String> allFields() {
    return jdbc.queryForList(
        "select t::text from ordering.customer_order t order by order_number", String.class);
  }
}
