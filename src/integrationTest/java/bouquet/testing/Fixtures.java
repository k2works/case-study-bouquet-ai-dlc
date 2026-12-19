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
            DELETE FROM planned_use; DELETE FROM planned_arrival;
            DELETE FROM stock_change; DELETE FROM stock_lot;
            DELETE FROM product_recipe_line; DELETE FROM product;
            DELETE FROM item; DELETE FROM supplier; DELETE FROM operation_entry
            """)
        .update();
  }
}
