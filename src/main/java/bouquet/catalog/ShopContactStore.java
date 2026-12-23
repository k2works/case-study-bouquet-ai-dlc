package bouquet.catalog;

import bouquet.shared.database.SqlTime;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** 店の連絡先の読み書き。決まった値の鍵で、1 行だけを持つ。 */
@Repository
class ShopContactStore {
  private final JdbcClient jdbc;

  ShopContactStore(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  Optional<ShopContact> find() {
    return jdbc.sql("/* catalog.findShopContact */ SELECT * FROM shop_contact")
        .query((row, number) -> contactOf(row))
        .optional();
  }

  /** 行を、まとまりが終わるまで押さえてから読む。 */
  Optional<ShopContact> lock() {
    return jdbc.sql("/* catalog.lockShopContact */ SELECT * FROM shop_contact FOR UPDATE")
        .query((row, number) -> contactOf(row))
        .optional();
  }

  /** 初めての登録。先に登録されていたら、何もせず false を返す。 */
  boolean insert(ShopContact contact) {
    return jdbc.sql(
                """
                /* catalog.insertShopContact */
                INSERT INTO shop_contact
                  (contact_key, phone_number, reception_hours, version, updated_by, updated_at)
                VALUES
                  ('shop', :phoneNumber, :receptionHours, :version, :updatedBy, :updatedAt)
                ON CONFLICT (contact_key) DO NOTHING
                """)
            .params(parametersOf(contact))
            .update()
        == 1;
  }

  void update(ShopContact contact) {
    jdbc.sql(
            """
            /* catalog.updateShopContact */
            UPDATE shop_contact
            SET phone_number = :phoneNumber, reception_hours = :receptionHours,
                version = :version, updated_by = :updatedBy, updated_at = :updatedAt
            """)
        .params(parametersOf(contact))
        .update();
  }

  private static ShopContact contactOf(ResultSet row) throws SQLException {
    return new ShopContact(
        row.getString("phone_number"),
        row.getString("reception_hours"),
        row.getInt("version"),
        row.getString("updated_by"),
        SqlTime.required(row, "updated_at"));
  }

  private static Map<String, Object> parametersOf(ShopContact contact) {
    return Map.of(
        "phoneNumber", contact.phoneNumber(),
        "receptionHours", contact.receptionHours(),
        "version", contact.version(),
        "updatedBy", contact.updatedBy(),
        "updatedAt", SqlTime.toSql(contact.updatedAt()));
  }
}
