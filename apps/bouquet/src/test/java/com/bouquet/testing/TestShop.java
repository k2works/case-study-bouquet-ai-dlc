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
