package com.bouquet.catalog.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bouquet.catalog.BouquetSnapshot;
import com.bouquet.catalog.SaleStatus;
import com.bouquet.testing.BrokenInsert;
import com.bouquet.testing.DatabaseTest;
import com.bouquet.testing.HeldChange;
import com.bouquet.testing.TestShop;
import java.sql.SQLException;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.transaction.support.TransactionTemplate;

/** 更新の回数、行の押さえ、花束の読み取りを確かめます（BR16.1、NFR8.15、NFR8.18、NFR8.24、NFR1.14）。 */
@Tag("u3")
class ProductRevisionTest extends DatabaseTest {

  @Autowired private ItemRepository items;
  @Autowired private BouquetRepository bouquets;
  @Autowired private CatalogReader reader;
  @Autowired private ProductLock lock;
  @Autowired private TransactionTemplate transaction;
  @Autowired private TestShop shop;

  @Test
  void 登録した直後の更新の回数は_1_で_保存のたびに_1_増える() {
    Item item = items.save(Item.unsaved("赤バラ", 5, 10, 2, "A 生花"));
    assertThat(item.revision()).isEqualTo(1);
    assertThat(items.save(item).revision()).isEqualTo(2);
    assertThat(jdbc.queryForObject("select revision from catalog.item", Integer.class))
        .isEqualTo(2);

    Bouquet bouquet = bouquets.save(bouquet("記念日のバラ", item.itemId()));
    assertThat(bouquet.revision()).isEqualTo(1);
    assertThat(bouquets.save(bouquet).revision()).isEqualTo(2);
    assertThat(jdbc.queryForObject("select revision from catalog.bouquet", Integer.class))
        .isEqualTo(2);
  }

  @Test
  void 行を押さえて_今の更新の回数と販売状態を読む() {
    long bouquetId = shop.bouquet("記念日のバラ", 5000);
    long itemId = itemOf(bouquetId);
    jdbc.update("update catalog.bouquet set revision = 4, sale_status = 'STOPPED'");
    jdbc.update("update catalog.item set revision = 3");

    transaction.executeWithoutResult(status -> {
      assertThat(lock.item(itemId)).contains(3);
      assertThat(lock.bouquet(bouquetId))
          .contains(new ProductLock.HeldBouquet(4, SaleStatus.STOPPED));
      assertThat(lock.item(999)).isEmpty();
      assertThat(lock.bouquet(999)).isEmpty();
    });
  }

  @Test
  void ほかの保存を待つのは_2_秒までである() throws SQLException {
    long itemId = itemOf(shop.bouquet("記念日のバラ", 5000));

    try (var _ = new HeldChange(jdbc, "select 1 from catalog.item for no key update")) {
      long startedAt = System.nanoTime();
      assertThatThrownBy(() ->
              transaction.execute(status -> {
                lock.limitWaiting();
                return lock.item(itemId);
              }))
          .isInstanceOf(DataAccessException.class);
      assertThat(Duration.ofNanos(System.nanoTime() - startedAt))
          .isBetween(Duration.ofMillis(1_900), Duration.ofSeconds(4));
    }
    assertThat(jdbc.queryForObject("show lock_timeout", String.class)).isEqualTo("0");
  }

  @Test
  void 先の保存が終わるのを待ってから_終わった後の値を読む() throws Exception {
    long bouquetId = shop.bouquet("記念日のバラ", 5000);

    try (var held =
            new HeldChange(
                jdbc, "update catalog.bouquet set revision = 2, sale_status = 'STOPPED'");
        var executor = Executors.newSingleThreadExecutor()) {
      var found =
          executor.<Optional<ProductLock.HeldBouquet>>submit(
              () -> transaction.execute(status -> lock.bouquet(bouquetId)));
      held.awaitWaiting(1);
      held.commit();

      assertThat(found.get()).contains(new ProductLock.HeldBouquet(2, SaleStatus.STOPPED));
    }
  }

  @Test
  void 単品を押さえている間も_その単品を使う花束を保存できる() {
    long itemId = shop.item("赤バラ");

    transaction.executeWithoutResult(status -> {
      lock.item(itemId);
      try (var executor = Executors.newSingleThreadExecutor()) {
        var saved = executor.submit(() -> bouquets.save(bouquet("記念日のバラ", itemId)));
        assertThat(saved).succeedsWithin(Duration.ofSeconds(4));
      }
    });
  }

  @Test
  void 花束の置き換えが途中で失敗したら_何も変わらない() {
    Bouquet saved = bouquets.save(bouquet("記念日のバラ", shop.item("赤バラ"), shop.item("カスミソウ")));
    Optional<BouquetSnapshot> before = reader.findBouquet(saved.bouquetId());
    Bouquet changed =
        new Bouquet(
            saved.bouquetId(),
            "春の花束",
            3000,
            SaleStatus.STOPPED,
            saved.composition().reversed(),
            saved.revision());

    try (var _ = new BrokenInsert(jdbc, "catalog.bouquet_component", "new.line_no = 1")) {
      assertThatThrownBy(() -> bouquets.save(changed)).isInstanceOf(DataAccessException.class);
    }

    assertThat(reader.findBouquet(saved.bouquetId())).isEqualTo(before);
    assertThat(jdbc.queryForObject("select revision from catalog.bouquet", Integer.class))
        .isEqualTo(1);
  }

  @Test
  void 花束の一覧は_販売停止も含めて登録した順に読み_修正の内容には更新の回数が付く() {
    long first = shop.bouquet("記念日のバラ", 5000);
    long second = shop.bouquet("春の花束", 3000);
    jdbc.update(
        "update catalog.bouquet set sale_status = 'STOPPED', revision = 7 where bouquet_id = ?",
        first);

    assertThat(reader.allBouquets())
        .extracting(BouquetSnapshot::bouquetId)
        .containsExactly(first, second);
    assertThat(reader.findBouquetToChange(first))
        .hasValueSatisfying(found -> {
          assertThat(found.revision()).isEqualTo(7);
          assertThat(found.content()).isEqualTo(reader.allBouquets().getFirst());
        });
    assertThat(reader.findBouquetToChange(999)).isEmpty();
  }

  @Test
  void 件数と行の数が増えても_問い合わせは_1_回である() {
    long bouquetId = shop.bouquet("記念日のバラ", 5000);
    assertOneQueryEach(bouquetId);

    IntStream.rangeClosed(2, 20).forEach(number -> shop.bouquet("花束 " + number, 1000));
    IntStream.range(1, 50).forEach(line -> addLine(bouquetId, line));
    assertOneQueryEach(bouquetId);

    assertThat(reader.allBouquets()).hasSize(20);
    assertThat(reader.findBouquet(bouquetId).orElseThrow().composition()).hasSize(50);
  }

  private void assertOneQueryEach(long bouquetId) {
    assertThat(queryCounter.countDuring(reader::allBouquets)).isEqualTo(1);
    assertThat(queryCounter.countDuring(reader::onSaleBouquets)).isEqualTo(1);
    assertThat(queryCounter.countDuring(() -> reader.findBouquet(bouquetId))).isEqualTo(1);
    assertThat(queryCounter.countDuring(() -> reader.findBouquetToChange(bouquetId))).isEqualTo(1);
  }

  private void addLine(long bouquetId, int line) {
    jdbc.update(
        "insert into catalog.bouquet_component values (?, ?, ?, 1)",
        bouquetId,
        line,
        shop.item("単品 " + line));
  }

  private long itemOf(long bouquetId) {
    return jdbc.queryForObject(
        "select item_id from catalog.bouquet_component where bouquet_id = ?",
        Long.class,
        bouquetId);
  }

  private static Bouquet bouquet(String name, Long... itemIds) {
    List<BouquetComponent> composition =
        List.of(itemIds).stream().map(itemId -> new BouquetComponent(itemId, 10)).toList();
    return Bouquet.unsaved(name, 5000, SaleStatus.ON_SALE, composition);
  }
}
