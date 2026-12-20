package com.bouquet.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bouquet.shared.ViolatedConstraint;
import com.bouquet.testing.DatabaseTest;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;

/** 商品の表が、決まりに反する行を入れないことを確かめます（BR3.1、BR3.2）。 */
@Tag("u1")
class CatalogSchemaTest extends DatabaseTest {

  @BeforeEach
  void 単品と花束を_1_つずつ入れる() {
    jdbc.update(
        """
        insert into catalog.item (name, shelf_life_days, purchase_unit, lead_time_days, supplier_name)
        values ('赤バラ', 5, 10, 2, 'A 生花')
        """);
    jdbc.update(
        "insert into catalog.bouquet (name, price, sale_status) values ('記念日のバラ', 5000, 'ON_SALE')");
    insertComponent(0, 1, 10);
  }

  @ParameterizedTest
  @CsvSource({
    "item,shelf_life_days,1", "item,shelf_life_days,365",
    "item,purchase_unit,1", "item,purchase_unit,9999",
    "item,lead_time_days,0", "item,lead_time_days,365",
    "bouquet,price,1", "bouquet,price,9999999",
    "bouquet_component,quantity,1", "bouquet_component,quantity,9999"
  })
  void 範囲の両端の数は入る(String table, String column, int value) {
    assertThatCode(() -> update(table, column, value)).doesNotThrowAnyException();
  }

  @ParameterizedTest
  @CsvSource({
    "item,shelf_life_days,0", "item,shelf_life_days,366",
    "item,purchase_unit,0", "item,purchase_unit,10000",
    "item,lead_time_days,-1", "item,lead_time_days,366",
    "bouquet,price,0", "bouquet,price,10000000",
    "bouquet_component,quantity,0", "bouquet_component,quantity,10000"
  })
  void 範囲の外の数は入らない(String table, String column, int value) {
    assertThatThrownBy(() -> update(table, column, value))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @ParameterizedTest
  @CsvSource({"item,name", "item,supplier_name", "bouquet,name"})
  void 名前は_100_文字まで入り_101_文字と空白だけは入らない(String table, String column) {
    assertThatCode(() -> update(table, column, "花".repeat(100))).doesNotThrowAnyException();
    assertThatThrownBy(() -> update(table, column, "花".repeat(101)))
        .isInstanceOf(DataIntegrityViolationException.class);
    assertThatThrownBy(() -> update(table, column, " \u3000"))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void 構成は_ある花束とある単品だけを指し_行の番号は重ならない() {
    assertThatThrownBy(() -> insertComponent(1, 999, 1))
        .isInstanceOf(DataIntegrityViolationException.class);
    assertThatThrownBy(() -> insertComponent(0, 1, 1)).isInstanceOf(DuplicateKeyException.class);
    assertThatThrownBy(() -> insertComponent(50, 1, 1))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void 販売状態は_2_つの値だけを入れられる() {
    assertThatCode(() -> update("bouquet", "sale_status", "STOPPED")).doesNotThrowAnyException();
    assertThatThrownBy(() -> update("bouquet", "sale_status", "SOLD"))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  @Tag("u3")
  void 更新の回数は_決まった値が_1_で_1_より小さくできない() {
    assertThat(jdbc.queryForObject("select revision from catalog.item", Integer.class))
        .isEqualTo(1);
    assertThat(jdbc.queryForObject("select revision from catalog.bouquet", Integer.class))
        .isEqualTo(1);
    assertRejectedBy("item_revision_range", () -> update("item", "revision", 0));
    assertRejectedBy("bouquet_revision_range", () -> update("bouquet", "revision", 0));
  }

  @Test
  @Tag("u3")
  void 前後に空白がある名前と_同じ名前は入らない() {
    assertRejectedBy("item_name_trimmed", () -> update("item", "name", "赤バラ\u3000"));
    assertRejectedBy("bouquet_name_trimmed", () -> update("bouquet", "name", "\t記念日のバラ"));
    assertRejectedBy(
        "item_name_key",
        () ->
            jdbc.update(
                """
                insert into catalog.item
                  (name, shelf_life_days, purchase_unit, lead_time_days, supplier_name)
                values ('赤バラ', 1, 1, 1, 'B 園芸')
                """));
    assertRejectedBy(
        "bouquet_name_key",
        () ->
            jdbc.update(
                """
                insert into catalog.bouquet (name, price, sale_status)
                values ('記念日のバラ', 1, 'STOPPED')
                """));
  }

  @Test
  @Tag("u3")
  void 一つの花束に_同じ単品は_1_行しか入らない() {
    assertRejectedBy("bouquet_component_item_key", () -> insertComponent(1, 1, 3));
  }

  private static void assertRejectedBy(String constraint, ThrowingCallable change) {
    assertThatThrownBy(change)
        .satisfies(failure -> assertThat(ViolatedConstraint.nameIn(failure)).contains(constraint));
  }

  private void update(String table, String column, Object value) {
    jdbc.update("update catalog.%s set %s = ?".formatted(table, column), value);
  }

  private void insertComponent(int lineNo, long itemId, int quantity) {
    jdbc.update(
        """
        insert into catalog.bouquet_component (bouquet_id, line_no, item_id, quantity)
        values (1, ?, ?, ?)
        """,
        lineNo,
        itemId,
        quantity);
  }
}
