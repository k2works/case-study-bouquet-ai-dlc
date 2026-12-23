package com.bouquet.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.TestShop;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;

/** 在庫の表が、決まりに反する行を入れないことを確かめます（NFR1.29、NFR1.30、NFR8.40）。 */
@Tag("u5")
class InventorySchemaTest extends DatabaseTest {

  @Autowired private TestShop shop;

  private long itemId;

  @BeforeEach
  void 単品を_1_つ作る() {
    itemId = shop.item("赤バラ");
  }

  @Test
  void 在庫の記録は_単品ごとに_1_つまで() {
    insertStock(itemId);

    assertThatThrownBy(() -> insertStock(itemId))
        .isInstanceOf(DuplicateKeyException.class)
        .hasMessageContaining("item_stock_pkey");
  }

  @ParameterizedTest
  @ValueSource(ints = {0, -1})
  void 版は_1_以上でなければ入らない(int version) {
    assertThatThrownBy(() -> insertStock(itemId, version))
        .isInstanceOf(DataIntegrityViolationException.class)
        .hasMessageContaining("item_stock_version_range");
  }

  @Test
  void 数えた日と更新者は_空では入らない() {
    assertThatThrownBy(() ->
            jdbc.update(
                """
                insert into inventory.item_stock
                  (item_id, counted_on, version, updated_at, updated_by_staff_id, updated_by_name)
                values (?, null, 1, timestamptz '2026-12-21T10:00:00+09:00', 1, '例 花子')
                """,
                itemId))
        .isInstanceOf(DataIntegrityViolationException.class)
        .hasMessageContaining("counted_on");
    assertThatThrownBy(() ->
            jdbc.update(
                """
                insert into inventory.item_stock
                  (item_id, counted_on, version, updated_at, updated_by_staff_id, updated_by_name)
                values (?, date '2026-12-21', 1, timestamptz '2026-12-21T10:00:00+09:00', null, '例 花子')
                """,
                itemId))
        .isInstanceOf(DataIntegrityViolationException.class)
        .hasMessageContaining("updated_by_staff_id");
    assertThatThrownBy(() ->
            jdbc.update(
                """
                insert into inventory.item_stock
                  (item_id, counted_on, version, updated_at, updated_by_staff_id, updated_by_name)
                values (?, date '2026-12-21', 1, timestamptz '2026-12-21T10:00:00+09:00', 1, '  ')
                """,
                itemId))
        .isInstanceOf(DataIntegrityViolationException.class)
        .hasMessageContaining("item_stock_updated_by_name_filled");
  }

  @Test
  void スタッフの番号は外部キーではなく_スタッフがいなくても入る() {
    assertThatCode(() -> insertStock(itemId)).doesNotThrowAnyException();
  }

  @Test
  void 在庫の行は_同じ入荷日が重なると入らない() {
    insertStock(itemId);
    insertLot(itemId, "2026-12-18", 28);

    assertThatThrownBy(() -> insertLot(itemId, "2026-12-18", 5))
        .isInstanceOf(DuplicateKeyException.class)
        .hasMessageContaining("stock_lot_pkey");
  }

  @Test
  void 在庫の行の数量は_0_以上で_0_も入り_負の数は入らない() {
    insertStock(itemId);

    assertThatCode(() -> insertLot(itemId, "2026-12-18", 0)).doesNotThrowAnyException();
    assertThatThrownBy(() -> insertLot(itemId, "2026-12-17", -1))
        .isInstanceOf(DataIntegrityViolationException.class)
        .hasMessageContaining("stock_lot_quantity_range");
  }

  @Test
  void 在庫の記録がない単品の行は入らない() {
    assertThatThrownBy(() -> insertLot(itemId, "2026-12-18", 1))
        .isInstanceOf(DataIntegrityViolationException.class)
        .hasMessageContaining("stock_lot_item_id_fkey");
  }

  @Test
  void 在庫の記録を消すと_行と入荷予定も消える() {
    insertStock(itemId);
    insertLot(itemId, "2026-12-18", 28);
    insertArrival(itemId, "2026-12-22", 20);

    jdbc.update("delete from inventory.item_stock where item_id = ?", itemId);

    assertThat(countOf("inventory.stock_lot")).isZero();
    assertThat(countOf("inventory.expected_arrival")).isZero();
  }

  @Test
  void 入荷予定の数量は_1_以上で_0_と負の数は入らない() {
    insertStock(itemId);

    assertThatCode(() -> insertArrival(itemId, "2026-12-22", 1)).doesNotThrowAnyException();
    assertThatThrownBy(() -> insertArrival(itemId, "2026-12-22", 0))
        .isInstanceOf(DataIntegrityViolationException.class)
        .hasMessageContaining("expected_arrival_quantity_range");
    assertThatThrownBy(() -> insertArrival(itemId, "2026-12-22", -3))
        .isInstanceOf(DataIntegrityViolationException.class)
        .hasMessageContaining("expected_arrival_quantity_range");
  }

  @Test
  void 同じ日に入荷予定を複数持て_番号は順に付く() {
    insertStock(itemId);

    insertArrival(itemId, "2026-12-22", 20);
    insertArrival(itemId, "2026-12-22", 10);

    assertThat(jdbc.queryForList("select arrival_id from inventory.expected_arrival", Long.class))
        .containsExactly(1L, 2L);
  }

  @Test
  void 在庫の記録がない単品の入荷予定は入らない() {
    assertThatThrownBy(() -> insertArrival(itemId, "2026-12-22", 5))
        .isInstanceOf(DataIntegrityViolationException.class)
        .hasMessageContaining("expected_arrival_item_id_fkey");
  }

  @Test
  void 入荷予定には_単品の番号と入荷する日の索引がある() {
    List<String> columns =
        jdbc.queryForList(
            """
            select a.attname
            from pg_index i
              join pg_class c on c.oid = i.indexrelid
              join pg_attribute a on a.attrelid = i.indrelid and a.attnum = any(i.indkey)
            where c.relname = 'expected_arrival_item_arrives_index'
            order by array_position(i.indkey::int[], a.attnum::int)
            """,
            String.class);

    assertThat(columns).containsExactly("item_id", "arrives_on");
  }

  private void insertStock(long item) {
    insertStock(item, 1);
  }

  private void insertStock(long item, int version) {
    jdbc.update(
        """
        insert into inventory.item_stock
          (item_id, counted_on, version, updated_at, updated_by_staff_id, updated_by_name)
        values (?, date '2026-12-21', ?, timestamptz '2026-12-21T10:00:00+09:00', 99, '例 花子')
        """,
        item,
        version);
  }

  private void insertLot(long item, String arrivedOn, int quantity) {
    jdbc.update(
        "insert into inventory.stock_lot (item_id, arrived_on, quantity) values (?, ?::date, ?)",
        item,
        arrivedOn,
        quantity);
  }

  private void insertArrival(long item, String arrivesOn, int quantity) {
    jdbc.update(
        "insert into inventory.expected_arrival (item_id, arrives_on, quantity)"
            + " values (?, ?::date, ?)",
        item,
        arrivesOn,
        quantity);
  }
}
