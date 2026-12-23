package bouquet.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.shared.Actor;
import bouquet.shared.Result;
import bouquet.shared.database.Transactions;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import bouquet.testing.Together;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u1")
@DisplayName("基本情報の読み書き（NFR7.2、NFR8.1、BR1.4、BR1.5、BR1.8）")
class CatalogStoreTest {
  private static final Actor ACTOR = Actor.staff("sato", true);
  private static final Instant NOW = Instant.parse("2026-04-01T00:00:00Z");

  private static TestDatabase database;
  private static TestApp app;
  private static CatalogStore store;

  @BeforeAll
  static void start() {
    database = TestDatabase.migrated();
    app = TestApp.withoutWeb(database.app(), new TestClock("2026-04-01T00:00:00Z"));
    store = app.get(CatalogStore.class);
  }

  @AfterAll
  static void stop() {
    app.close();
  }

  @BeforeEach
  void clear() {
    database.asOwner().sql("DELETE FROM item; DELETE FROM supplier").update();
  }

  @Test
  @DisplayName("読んだときの版と今の版が同じときだけ変え、版を 1 増やす")
  void updatesOnlySameVersion() {
    store.insertSupplier(supplier("S1", "花の市場"));

    assertThat(store.updateSupplier(supplier("S1", "花の卸"), 1)).isTrue();
    assertThat(store.updateSupplier(supplier("S1", "花の問屋"), 1)).isFalse();

    var current = store.findSupplier("S1").orElseThrow();
    assertThat(current.name()).isEqualTo("花の卸");
    assertThat(current.version()).isEqualTo(2);
  }

  @Test
  @DisplayName("同じコードを同時に 5 人が登録しても、1 人だけが登録できる")
  void insertsCodeOnce() {
    store.insertSupplier(supplier("S1", "花の市場"));

    var results = Together.run(5, i -> store.insertItem(item("BA001", "バラ " + i)));

    assertThat(results).containsExactlyInAnyOrder(true, false, false, false, false);
  }

  @Test
  @DisplayName("一覧は、名称の順、同じ名称なら番号の順に、頼まれた分だけを読む")
  void listsPartInOrder() {
    store.insertSupplier(supplier("S3", "花の市場"));
    store.insertSupplier(supplier("S2", "青山生花"));
    store.insertSupplier(supplier("S1", "花の市場"));
    store.insertItem(item("BA001", "バラ 赤"));
    store.insertItem(item("BA002", "バラ 白"));

    var all = store.listSuppliers(true, 0, 50);
    assertThat(all.stream().filter(line -> line.supplier().name().equals("花の市場")))
        .extracting(line -> line.supplier().supplierId())
        .containsExactly("S1", "S3");
    assertThat(all)
        .filteredOn(line -> line.supplier().supplierId().equals("S1"))
        .extracting(SupplierSummary::itemCount)
        .containsExactly(2);
    assertThat(store.listSuppliers(true, 1, 1)).containsExactly(all.get(1));
  }

  @Test
  @DisplayName("単品は、頼まれた順によらずコードの順に押さえ、ないものは返さない")
  void locksItemsInCodeOrder() {
    store.insertSupplier(supplier("S1", "花の市場"));
    store.insertItem(item("A-1", "花 1"));
    store.insertItem(item("A1", "花 2"));
    store.insertItem(item("B1", "花 3"));

    assertThat(lock(List.of("B1", "NONE", "A1", "A-1")))
        .extracting(LockedItem::itemCode)
        .containsExactly("A-1", "A1", "B1")
        .isSorted();
  }

  @Test
  @DisplayName("逆の順で頼む 2 人が繰り返し押さえても、待ち合いで動けなくならない")
  void neverDeadlocks() {
    store.insertSupplier(supplier("S1", "花の市場"));
    store.insertItem(item("A1", "花 1"));
    store.insertItem(item("B1", "花 2"));

    var results =
        Together.run(
            2,
            person -> {
              var order = person == 0 ? List.of("A1", "B1") : List.of("B1", "A1");
              var locked = 0;
              for (var i = 0; i < 100; i++) {
                locked += lock(order).size();
              }
              return locked;
            });

    assertThat(results).containsExactly(200, 200);
  }

  private static List<LockedItem> lock(List<String> codes) {
    return app.get(Transactions.class)
        .runInOneTransaction(ACTOR, () -> Result.done(store.lockItems(codes)))
        .value();
  }

  private static SupplierRecord supplier(String id, String name) {
    return new SupplierRecord(id, name, "03-1111-1111", true, false, 1, "sato", NOW);
  }

  private static ItemRecord item(String code, String name) {
    return new ItemRecord(code, name, "S1", 3, 2, 100, true, false, 1, "sato", NOW);
  }
}
