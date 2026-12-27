package bouquet.testing;

import org.springframework.jdbc.core.simple.JdbcClient;

/** 業務の部品を通さずに、テストの前提だけを入れる。 */
public final class Fixtures {
  private Fixtures() {}

  public static void supplier(JdbcClient jdbc, String supplierId, String name) {
    jdbc.sql(
            """
            INSERT INTO supplier (supplier_id, name, contact, updated_by, updated_at)
            VALUES (:id, :name, '03-1111-1111', 'sato', now())
            """)
        .param("id", supplierId)
        .param("name", name)
        .update();
  }

  /** 品質維持可能日数だけを選べる単品。仕入先 S1 がなければ作る。 */
  public static void item(JdbcClient jdbc, String itemCode, int shelfLifeDays) {
    jdbc.sql(
            """
            INSERT INTO supplier (supplier_id, name, contact, updated_by, updated_at)
            VALUES ('S1', '花の市場', '03-1111-1111', 'sato', now())
            ON CONFLICT DO NOTHING
            """)
        .update();
    jdbc.sql(
            """
            INSERT INTO item
              (item_code, name, supplier_id, shelf_life_days, lead_time_days, purchase_unit,
               updated_by, updated_at)
            VALUES (:code, :name, 'S1', :days, 2, 100, 'sato', now())
            """)
        .param("code", itemCode)
        .param("name", "花 " + itemCode)
        .param("days", shelfLifeDays)
        .update();
  }

  /** 基本情報、在庫、予定をすべて消す。 */
  public static void clearBusinessData(JdbcClient owner) {
    owner
        .sql(
            """
            DELETE FROM order_delivery_change;
            DELETE FROM shop_order_material; DELETE FROM shop_order; DELETE FROM order_draft;
            DELETE FROM customer_session; DELETE FROM customer_login_attempt; DELETE FROM customer;
            ALTER SEQUENCE order_number_seq RESTART WITH 1;
            DELETE FROM purchase_order; UPDATE purchase_number_counter SET last_number = 0;
            DELETE FROM planned_use; DELETE FROM planned_arrival;
            DELETE FROM stock_change; DELETE FROM stock_lot;
            DELETE FROM product_recipe_line; DELETE FROM product;
            DELETE FROM item; DELETE FROM supplier; DELETE FROM product_photo;
            DELETE FROM shop_contact; DELETE FROM operation_entry;
            UPDATE service_state SET is_suspended = false, reason = NULL, changed_at = now()
            """)
        .update();
  }

  /** 構成の単品を 1 本ずつ使う商品。単品は先に作っておく。 */
  public static void product(JdbcClient jdbc, String productCode, String... itemCodes) {
    jdbc.sql(
            """
            INSERT INTO product
              (product_code, name, description, price_including_tax, updated_by, updated_at)
            VALUES (:code, :name, '', 3300, 'sato', now())
            """)
        .param("code", productCode)
        .param("name", "花束 " + productCode)
        .update();
    for (var i = 0; i < itemCodes.length; i++) {
      jdbc.sql("INSERT INTO product_recipe_line VALUES (:product, :line, :item, 1)")
          .param("product", productCode)
          .param("line", i + 1)
          .param("item", itemCodes[i])
          .update();
    }
  }

  /** 使用中の担当者。パスワードは決めず、ログインはできない。 */
  public static void staff(JdbcClient jdbc, String staffId, String name, boolean isAdmin) {
    jdbc.sql(
            """
            INSERT INTO staff_member (staff_id, name, is_admin, password_proof, is_temporary)
            VALUES (:id, :name, :isAdmin, 'なし', false)
            """)
        .param("id", staffId)
        .param("name", name)
        .param("isAdmin", isAdmin)
        .update();
  }

  /** 停止中にする。table は supplier、item、product のどれか。 */
  public static void stop(JdbcClient jdbc, String table, String code) {
    var key = table.equals("supplier") ? "supplier_id" : table + "_code";
    jdbc.sql("UPDATE %s SET is_active = false WHERE %s = :code".formatted(table, key))
        .param("code", code)
        .update();
  }
}
