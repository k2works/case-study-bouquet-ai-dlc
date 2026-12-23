package com.bouquet.inventory.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bouquet.testing.BrokenInsert;
import com.bouquet.testing.Concurrently;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.HeldChange;
import com.bouquet.testing.TestShop;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

/** 在庫の書き込みを確かめます（BR26.1〜BR26.3、NFR8.39、NFR8.40、NFR8.42）。データベースは本物です。 */
@Tag("u5")
class StockWritesTest extends DatabaseTest {

  private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-21T10:00:00+09:00");

  @Autowired private StockWrites writes;
  @Autowired private StockQueries queries;
  @Autowired private TransactionTemplate transaction;
  @Autowired private TestShop shop;

  @Test
  void 初めての保存は_挿入して_版_1_と更新者を記録する() {
    long itemId = shop.item("赤バラ");

    boolean saved = writes.saveStock(itemId, 0, stamp("2026-12-21", 7, "例 花子"));

    assertThat(saved).isTrue();
    assertThat(queries.stock(itemId))
        .contains(new StoredStock(1, LocalDate.parse("2026-12-21"), NOW, 7, "例 花子"));
  }

  @Test
  void 記録がないのに版_1_以上で保存すると_0_行で_何も入らない() {
    long itemId = shop.item("赤バラ");

    assertThat(writes.saveStock(itemId, 1, stamp("2026-12-21", 7, "例 花子"))).isFalse();
    assertThat(countOf("inventory.item_stock")).isZero();
  }

  @Test
  void 同じ版での_2_件目の初めての保存は_0_行になり_1_件目の内容が残る() {
    long itemId = shop.item("赤バラ");
    writes.saveStock(itemId, 0, stamp("2026-12-21", 7, "例 花子"));

    boolean second = writes.saveStock(itemId, 0, stamp("2026-12-19", 8, "例 次郎"));

    assertThat(second).isFalse();
    assertThat(queries.stock(itemId).orElseThrow().updatedByName()).isEqualTo("例 花子");
    assertThat(queries.version(itemId)).isEqualTo(1);
  }

  @Test
  void 版が合うときだけ更新し_版を_1_増やして更新者を記録する() {
    long itemId = shop.item("赤バラ");
    StockRows.stock(jdbc, itemId, "2026-12-20", 3);

    boolean saved = writes.saveStock(itemId, 3, stamp("2026-12-21", 9, "例 次郎"));

    assertThat(saved).isTrue();
    assertThat(queries.stock(itemId))
        .contains(new StoredStock(4, LocalDate.parse("2026-12-21"), NOW, 9, "例 次郎"));
  }

  @Test
  void 版が違うときは_0_行で_何も変わらない() {
    long itemId = shop.item("赤バラ");
    StockRows.stock(jdbc, itemId, "2026-12-20", 3);

    boolean saved = writes.saveStock(itemId, 2, stamp("2026-12-21", 9, "例 次郎"));

    assertThat(saved).isFalse();
    assertThat(queries.stock(itemId).orElseThrow().version()).isEqualTo(3);
    assertThat(queries.stock(itemId).orElseThrow().countedOn())
        .isEqualTo(LocalDate.parse("2026-12-20"));
  }

  @Test
  void 在庫の行は_前の行をすべて置き換える() {
    long itemId = shop.item("赤バラ");
    StockRows.stock(jdbc, itemId, "2026-12-20", 1);
    StockRows.lot(jdbc, itemId, "2026-12-15", 4);
    StockRows.lot(jdbc, itemId, "2026-12-16", 6);

    writes.replaceLots(
        itemId,
        List.of(
            new StoredLot(LocalDate.parse("2026-12-16"), 9),
            new StoredLot(LocalDate.parse("2026-12-18"), 0)));

    assertThat(queries.lots(itemId))
        .containsExactly(
            new StoredLot(LocalDate.parse("2026-12-16"), 9),
            new StoredLot(LocalDate.parse("2026-12-18"), 0));
  }

  @Test
  void 行を空にして置き換えると_行がなくなる() {
    long itemId = shop.item("赤バラ");
    StockRows.stock(jdbc, itemId, "2026-12-20", 1);
    StockRows.lot(jdbc, itemId, "2026-12-15", 4);

    writes.replaceLots(itemId, List.of());

    assertThat(queries.lots(itemId)).isEmpty();
  }

  @Test
  void 入荷予定は_追加_修正_削除ができ_同じ日に複数の件を持てる() {
    long itemId = shop.item("赤バラ");
    StockRows.stock(jdbc, itemId, "2026-12-21", 1);
    long first = StockRows.arrival(jdbc, itemId, "2026-12-22", 10);
    long second = StockRows.arrival(jdbc, itemId, "2026-12-23", 20);
    long third = StockRows.arrival(jdbc, itemId, "2026-12-24", 30);

    writes.addArrivals(
        itemId,
        List.of(
            new StockWrites.NewArrival(LocalDate.parse("2026-12-22"), 5),
            new StockWrites.NewArrival(LocalDate.parse("2026-12-22"), 6)));
    boolean changed = writes.changeArrival(itemId, second, LocalDate.parse("2026-12-25"), 21);
    int deleted = writes.deleteArrivals(itemId, List.of(third));

    assertThat(changed).isTrue();
    assertThat(deleted).isEqualTo(1);
    assertThat(queries.allArrivals(itemId))
        .extracting(a -> a.arrivesOn() + ":" + a.quantity())
        .containsExactly("2026-12-22:10", "2026-12-22:5", "2026-12-22:6", "2026-12-25:21");
    assertThat(queries.allArrivals(itemId)).extracting(StoredArrival::arrivalId).contains(first);
  }

  @Test
  void ほかの単品の件は_修正も削除もできない() {
    long mine = shop.item("赤バラ");
    long other = shop.item("白バラ");
    StockRows.stock(jdbc, mine, "2026-12-21", 1);
    StockRows.stock(jdbc, other, "2026-12-21", 1);
    long theirs = StockRows.arrival(jdbc, other, "2026-12-22", 10);

    assertThat(writes.changeArrival(mine, theirs, LocalDate.parse("2026-12-23"), 1)).isFalse();
    assertThat(writes.deleteArrivals(mine, List.of(theirs))).isZero();
    assertThat(queries.allArrivals(other))
        .containsExactly(new StoredArrival(theirs, LocalDate.parse("2026-12-22"), 10));
  }

  @Test
  void 途中で失敗したら_記録も行も入荷予定も変わらない() {
    long itemId = shop.item("赤バラ");
    StockRows.stock(jdbc, itemId, "2026-12-20", 1);
    StockRows.lot(jdbc, itemId, "2026-12-15", 4);
    long arrival = StockRows.arrival(jdbc, itemId, "2026-12-22", 10);

    try (var _ = new BrokenInsert(jdbc, "inventory.stock_lot", "new.quantity = 77")) {
      assertThatThrownBy(() ->
              transaction.executeWithoutResult(status -> {
                writes.saveStock(itemId, 1, stamp("2026-12-21", 9, "例 次郎"));
                writes.deleteArrivals(itemId, List.of(arrival));
                writes.replaceLots(
                    itemId, List.of(new StoredLot(LocalDate.parse("2026-12-16"), 77)));
              }))
          .hasStackTraceContaining("こわしました");
    }

    assertThat(queries.stock(itemId).orElseThrow().version()).isEqualTo(1);
    assertThat(queries.stock(itemId).orElseThrow().countedOn())
        .isEqualTo(LocalDate.parse("2026-12-20"));
    assertThat(queries.lots(itemId))
        .containsExactly(new StoredLot(LocalDate.parse("2026-12-15"), 4));
    assertThat(queries.allArrivals(itemId)).hasSize(1);
  }

  @Test
  void 同じ版で同時に_10_件の更新が届いても_1_件だけが通り_版は_1_だけ増える() throws Exception {
    long itemId = shop.item("赤バラ");
    StockRows.stock(jdbc, itemId, "2026-12-20", 1);

    List<Boolean> results =
        Concurrently.run(
            10,
            () ->
                transaction.execute(
                    status -> writes.saveStock(itemId, 1, stamp("2026-12-21", 9, "例 次郎"))));

    assertThat(results).filteredOn(saved -> saved).hasSize(1);
    assertThat(queries.version(itemId)).isEqualTo(2);
  }

  @Test
  void 記録がない単品への同時の初めての保存が_10_件届いても_1_件だけが通り_故障にならない() throws Exception {
    long itemId = shop.item("赤バラ");

    List<Boolean> results =
        Concurrently.run(
            10,
            () ->
                transaction.execute(
                    status -> writes.saveStock(itemId, 0, stamp("2026-12-21", 9, "例 次郎"))));

    assertThat(results).filteredOn(saved -> saved).hasSize(1);
    assertThat(queries.version(itemId)).isEqualTo(1);
  }

  @Test
  void 先の更新が確定するのを待ってから_版を比べ直して_0_行になる() throws Exception {
    long itemId = shop.item("赤バラ");
    StockRows.stock(jdbc, itemId, "2026-12-20", 1);

    try (HeldChange held =
        new HeldChange(
            jdbc,
            "update inventory.item_stock set version = version + 1 where item_id = " + itemId)) {
      CompletableFuture<Boolean> waiting =
          CompletableFuture.supplyAsync(() ->
              transaction.execute(
                  status -> writes.saveStock(itemId, 1, stamp("2026-12-21", 9, "例 次郎"))));
      held.awaitWaiting(1);
      assertThat(waiting).isNotDone();
      held.commit();

      assertThat(waiting.get()).isFalse();
    }
    assertThat(queries.version(itemId)).isEqualTo(2);
  }

  @Test
  void 別々の単品の保存は_互いに待たず_すべて通る() throws Exception {
    List<Long> items = List.of(shop.item("赤バラ"), shop.item("白バラ"), shop.item("黄バラ"));
    items.forEach(id -> StockRows.stock(jdbc, id, "2026-12-20", 1));

    try (var _ =
        new HeldChange(
            jdbc,
            "update inventory.item_stock set version = version + 1 where item_id = "
                + items.getFirst())) {
      boolean saved =
          transaction.execute(
              status -> writes.saveStock(items.get(1), 1, stamp("2026-12-21", 9, "例 次郎")));

      assertThat(saved).isTrue();
    }
  }

  private static StockWrites.Stamp stamp(String countedOn, long staffId, String name) {
    return new StockWrites.Stamp(LocalDate.parse(countedOn), NOW, staffId, name);
  }
}
