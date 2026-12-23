package com.bouquet.testing;

import org.springframework.boot.test.context.TestComponent;
import org.springframework.jdbc.core.JdbcTemplate;

/** テスト用の単品、花束、受注を、表に直接入れます。 */
@TestComponent
public class TestShop {

  private final JdbcTemplate jdbc;

  public TestShop(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  /** 単品を作り、その番号を返します。 */
  public long item(String name) {
    return jdbc.queryForObject(
        """
        insert into catalog.item
          (name, shelf_life_days, purchase_unit, lead_time_days, supplier_name)
        values (?, 5, 10, 2, 'A 生花') returning item_id
        """,
        Long.class,
        name);
  }

  /** 単品 1 つを使う、販売中の花束を作り、その番号を返します。 */
  public long bouquet(String name, int price) {
    long itemId = item(name + "の花材");
    Long bouquetId =
        jdbc.queryForObject(
            """
            insert into catalog.bouquet (name, price, sale_status)
            values (?, ?, 'ON_SALE') returning bouquet_id
            """,
            Long.class,
            name,
            price);
    jdbc.update(
        """
        insert into catalog.bouquet_component (bouquet_id, line_no, item_id, quantity)
        values (?, 0, ?, 10)
        """,
        bouquetId,
        itemId);
    return bouquetId;
  }

  /** 受注を、決まった件数だけ作ります。どの受注も、単品 1 つの花束です。 */
  public void orders(int count) {
    jdbc.update(
        """
        insert into ordering.customer_order (
          order_number, channel, status, received_at, submission_key, customer_id, orderer_name,
          orderer_phone, bouquet_id, bouquet_name, price, delivery_date, shipping_date,
          recipient_name, recipient_address, recipient_phone, message)
        select number, 'WEB', 'ACCEPTED',
          '2026-12-21T10:00:00+09:00', 'key-' || number, 1, '例 太郎',
          '000-0000-0001', 1, '記念日のバラ', 5000, date '2026-12-25' + n % 30,
          date '2026-12-24' + n % 30, '例 花子', '東京都例区例町 1-2-3', '000-0000-0002', 'おめでとう'
        from (select n, nextval('ordering.order_number_seq') as number
              from generate_series(1, ?) n) numbered
        """,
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

  /** 注文の入力です。ほかの人の情報と区別できる、例用の値を使います。 */
  public static String[] orderEntry(long bouquetId) {
    return new String[] {
      "bouquetId", String.valueOf(bouquetId),
      "deliveryDate", "2026-12-25",
      "recipientName", "例 花子",
      "recipientAddress", "東京都例区例町 1-2-3",
      "recipientPhone", "000-0000-0002",
      "message", "お誕生日おめでとう"
    };
  }
}
