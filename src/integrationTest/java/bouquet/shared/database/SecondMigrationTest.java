package bouquet.shared.database;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import bouquet.testing.Fixtures;
import bouquet.testing.TestDatabase;
import java.sql.SQLException;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.NestedExceptionUtils;

@Tag("u2")
@DisplayName("番号 2 の表の変更（NFR3.12、NFR9.8、BR10.2、BR12.2）")
class SecondMigrationTest {
  private static TestDatabase database;

  @BeforeAll
  static void prepare() {
    database = TestDatabase.migrated();
    var owner = database.asOwner();
    Fixtures.item(owner, "BA001", 3);
    owner.sql(PRODUCTS).update();
    owner
        .sql(
            """
            INSERT INTO operation_entry (entry_id, occurred_at, actor_kind, operation_kind,
                target_kind, target_id, content)
              VALUES ('E1', now(), 'system', 'item.deleted', 'item', 'BA001', '内容')
            """)
        .update();
  }

  private static final String PRODUCTS =
      """
      INSERT INTO product (product_code, name, description, price_including_tax, updated_by, updated_at)
        VALUES ('HT001', '春のブーケ', '', 3300, 'sato', now()),
               ('HT002', '夏のブーケ', '', 3300, 'sato', now());
      """;

  @Test
  @DisplayName("Unit 1 の表とデータに当てても、中身が残り、2 回続けても変わらない")
  void addsToFirstVersion() {
    var target = TestDatabase.empty();
    Flyway.configure().dataSource(target.ownerDataSource()).target("1").load().migrate();
    Fixtures.item(target.asOwner(), "BA001", 3);
    target.asOwner().sql(PRODUCTS).update();
    target
        .asOwner()
        .sql(
            "INSERT INTO staff_member (staff_id, name, is_admin, password_proof, is_temporary)"
                + " VALUES ('sato', '佐藤', true, 'x', false)")
        .update();
    var migration = new DatabaseMigration(target.ownerDataSource());

    // 番号 1 の後に当たる変更は、番号 2 と、Unit 3 の番号 3 の 2 つ。
    // 番号 2、3、4 の 3 つ（Unit 4 で番号 4 が足されたため、2 から 3 に直した）。
    // 番号 2、3、4、5 の 4 つ（Unit 5 で番号 5 が足されたため、3 から 4 に直した）。
    // 番号 2、3、4、5、6 の 5 つ（Unit 6 で番号 6 が足されたため、4 から 5 に直した）。
    assertThat(migration.migrate()).isEqualTo(6);
    assertThat(migration.migrate()).isZero();

    assertThat(target.asOwner().sql("SELECT name FROM product").query(String.class).list())
        .containsExactlyInAnyOrder("春のブーケ", "夏のブーケ");
    var staff =
        target
            .asOwner()
            .sql("SELECT name, updated_by, updated_at FROM staff_member")
            .query()
            .singleRow();
    assertThat(staff)
        .containsEntry("name", "佐藤")
        .containsEntry("updated_by", null)
        .containsEntry("updated_at", null);
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      textBlock =
          """
          2つ目の店の連絡先 | INSERT INTO shop_contact (contact_key, phone_number, reception_hours, updated_by, updated_at) VALUES ('shop', '0312345678', '10時から', 'sato', now()), ('shop', '0312345678', '10時から', 'sato', now())
          決まった値でない店の連絡先 | INSERT INTO shop_contact (contact_key, phone_number, reception_hours, updated_by, updated_at) VALUES ('second', '0312345678', '10時から', 'sato', now())
          情報のない写真 | UPDATE product SET photo = 'none' WHERE product_code = 'HT001'
          2つの商品に付く写真 | WITH added AS (INSERT INTO product_photo (photo_id, format, stored_at) VALUES ('0123456789abcdef0123456789abcdef', 'jpeg', now())) UPDATE product SET photo = '0123456789abcdef0123456789abcdef'
          ない形式の写真 | INSERT INTO product_photo (photo_id, format, stored_at) VALUES ('0123456789abcdef0123456789abcdef', 'gif', now())
          """)
  @DisplayName("店の連絡先は 1 行だけ、写真は情報のあるものを 1 つの商品だけに付けられる")
  void rejectsInvalidRow(String name, String sql) {
    assertThat(sqlState(() -> database.asOwner().sql(sql).update())).as(name).startsWith("23");
  }

  @Test
  @DisplayName("ふだんの使い手は、商品、単品、仕入先、写真の情報を消せ、店の連絡先を書ける")
  void appUserCanDeleteBasicInformation() {
    var app = database.asApp();
    app.sql(
            "INSERT INTO product_photo (photo_id, format, stored_at)"
                + " VALUES ('00000000000000000000000000000000', 'png', now())")
        .update();
    app.sql("UPDATE product_photo SET detached_at = now()").update();
    app.sql(
            "INSERT INTO shop_contact"
                + " (contact_key, phone_number, reception_hours, updated_by, updated_at)"
                + " VALUES ('shop', '0312345678', '10時から', 'sato', now())")
        .update();
    app.sql("UPDATE shop_contact SET version = version + 1").update();

    for (var table : new String[] {"product_photo", "product", "item", "supplier"}) {
      assertThat(app.sql("DELETE FROM " + table).update()).as(table).isPositive();
    }
    Fixtures.item(database.asOwner(), "BA001", 3);
    database.asOwner().sql(PRODUCTS).update();
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "UPDATE operation_entry SET content = 'x'",
        "DELETE FROM operation_entry",
        "DELETE FROM shop_contact",
        "DELETE FROM staff_member",
      })
  @DisplayName("ふだんの使い手は、操作の記録を変えも消しもできず、店の連絡先と担当者を消せない")
  void appUserCannot(String sql) {
    assertThat(sqlState(() -> database.asApp().sql(sql).update())).isEqualTo("42501");
  }

  private static String sqlState(Runnable work) {
    var cause = NestedExceptionUtils.getRootCause(catchThrowable(work::run));
    return cause instanceof SQLException e ? e.getSQLState() : String.valueOf(cause);
  }
}
