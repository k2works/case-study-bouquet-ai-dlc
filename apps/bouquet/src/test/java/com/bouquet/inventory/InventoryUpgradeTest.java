package com.bouquet.inventory;

import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.SeparateDatabase;
import com.bouquet.testing.TestShop;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;

/** V6 までの形のデータベースに V7 を当てたときの、データの残り方を確かめます（NFR8.48）。 */
@Tag("u5")
class InventoryUpgradeTest extends DatabaseTest {

  private static final String U4 = "6";
  private static final String U5 = "7";

  private static final List<String> TABLES =
      List.of(
          "accounts.customer",
          "accounts.staff_member",
          "catalog.item",
          "catalog.bouquet",
          "catalog.bouquet_component",
          "ordering.customer_order",
          "ordering.customer_order_component");

  @Autowired private Environment environment;

  private SeparateDatabase database;
  private JdbcTemplate old;
  private TestShop shop;

  @BeforeEach
  void V6_までの形のデータベースを別に作る() {
    database = new SeparateDatabase(jdbc, environment);
    old = database.jdbc();
    shop = new TestShop(old);
    database.migrateTo(U4);
  }

  @AfterEach
  void 別に作ったデータベースを消す() {
    database.close();
  }

  @Test
  void 今ある表とデータは変わらず_新しい表は空でできる() {
    shop.bouquet("記念日のバラ", 5000);
    shop.orders(3);
    List<String> before = rows();

    assertThat(database.migrateTo(U5)).isEqualTo(1);

    assertThat(rows()).isEqualTo(before).isNotEmpty();
    assertThat(
            old.queryForList(
                """
                select table_name from information_schema.tables
                where table_schema = 'inventory' order by table_name
                """,
                String.class))
        .containsExactly("expected_arrival", "item_stock", "stock_lot");
    for (String table : List.of("item_stock", "stock_lot", "expected_arrival")) {
      assertThat(old.queryForObject("select count(*) from inventory." + table, Long.class))
          .as(table)
          .isZero();
    }
  }

  @Test
  void 今ある表の形は変わらない() {
    List<String> before = columns();

    database.migrateTo(U5);

    assertThat(columns()).isEqualTo(before).isNotEmpty();
  }

  @Test
  void もう一度動かしても変わらない() {
    database.migrateTo(U5);

    assertThat(database.migrateTo(U5)).isZero();
  }

  @Test
  void 動かした後は_在庫を入れられる() {
    long itemId = shop.item("赤バラ");
    database.migrateTo(U5);

    old.update(
        """
        insert into inventory.item_stock
          (item_id, counted_on, version, updated_at, updated_by_staff_id, updated_by_name)
        values (?, date '2026-12-21', 1, timestamptz '2026-12-21T10:00:00+09:00', 1, '例 花子')
        """,
        itemId);

    assertThat(old.queryForObject("select count(*) from inventory.item_stock", Long.class))
        .isEqualTo(1);
  }

  private List<String> rows() {
    List<String> rows = new ArrayList<>();
    for (String table : TABLES) {
      rows.addAll(
          old.queryForList(
              "select to_jsonb(t)::text as line from %s t order by line".formatted(table),
              String.class));
    }
    return rows;
  }

  private List<String> columns() {
    return old.queryForList(
        """
        select table_schema || '.' || table_name || '.' || column_name || ':' || data_type
        from information_schema.columns
        where table_schema in ('accounts', 'catalog', 'ordering')
        order by 1
        """,
        String.class);
  }
}
