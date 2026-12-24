package com.bouquet.projection;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.projection.screen.ProjectionPage;
import com.bouquet.shared.Result;
import org.springframework.jdbc.core.JdbcTemplate;

/** 在庫推移のテストで使う、表への直接の書き込みと、結果の取り出しです。 */
public final class ProjectionScenes {

  private ProjectionScenes() {}

  /** 在庫の記録を入れます。 */
  public static void stock(JdbcTemplate jdbc, long itemId, String countedOn) {
    jdbc.update(
        """
        insert into inventory.item_stock
          (item_id, counted_on, version, updated_at, updated_by_staff_id, updated_by_name)
        values (?, ?::date, 1, timestamptz '2026-12-20T09:00:00+09:00', 7, '更新者 花子')
        """,
        itemId,
        countedOn);
  }

  public static void lot(JdbcTemplate jdbc, long itemId, String arrivedOn, int quantity) {
    jdbc.update(
        "insert into inventory.stock_lot (item_id, arrived_on, quantity) values (?, ?::date, ?)",
        itemId,
        arrivedOn,
        quantity);
  }

  public static long arrival(JdbcTemplate jdbc, long itemId, String arrivesOn, int quantity) {
    return jdbc.queryForObject(
        """
        insert into inventory.expected_arrival (item_id, arrives_on, quantity)
        values (?, ?::date, ?) returning arrival_id
        """,
        Long.class,
        itemId,
        arrivesOn,
        quantity);
  }

  /** 単品 1 つを、決まった本数だけ使う受注を、1 件入れます。取り消した受注は、出庫予定に入りません。 */
  public static long order(
      JdbcTemplate jdbc, long itemId, String shippingDate, int quantity, boolean cancelled) {
    Long number =
        jdbc.queryForObject(
            """
            insert into ordering.customer_order (
              order_number, channel, status, received_at, submission_key, customer_id,
              orderer_name, orderer_phone, bouquet_id, bouquet_name, price, delivery_date,
              shipping_date, recipient_name, recipient_address, recipient_phone, message,
              cancelled_at, cancelled_by_staff_id, cancelled_by_name)
            select number, 'WEB', case when ? then 'CANCELLED' else 'ACCEPTED' end,
              timestamptz '2026-12-20T10:00:00+09:00', 'key-' || number, 1, '例 太郎',
              '000-0000-0001', 1, '記念日のバラ', 5000, ?::date + 1,
              ?::date,'例 花子', '東京都例区例町 1-2-3', '000-0000-0002', 'おめでとう',
              case when ? then timestamptz '2026-12-20T11:00:00+09:00' end,
              case when ? then 1::bigint end, case when ? then '例 花子' end
            from (select nextval('ordering.order_number_seq') as number) n
            returning order_number
            """,
            Long.class,
            cancelled,
            shippingDate,
            shippingDate,
            cancelled,
            cancelled,
            cancelled);
    jdbc.update(
        """
        insert into ordering.customer_order_component
          (order_number, line_no, item_id, item_name, quantity)
        values (?, 0, ?, '赤バラ', ?)
        """,
        number,
        itemId,
        quantity);
    return number;
  }

  static ProjectionPage pageOf(Result<ProjectionPage> result) {
    assertThat(result).isInstanceOf(Result.Ok.class);
    return ((Result.Ok<ProjectionPage>) result).value();
  }
}
