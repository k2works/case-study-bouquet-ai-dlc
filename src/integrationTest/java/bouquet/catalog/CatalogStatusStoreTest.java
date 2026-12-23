package bouquet.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.shared.Actor;
import bouquet.testing.Fixtures;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

@Tag("u2")
@DisplayName("停止中のものの読み取りと、押さえる順（BR8.2、BR8.4、BR8.5、BR8.10、BR8.11、NFR7.5）")
class CatalogStatusStoreTest {
  private static final List<String> QUERIES = new CopyOnWriteArrayList<>();

  private static JdbcClient owner;
  private static TestApp app;
  private static CatalogStore store;

  @BeforeAll
  static void start() {
    var database = TestDatabase.migrated();
    owner = database.asOwner();
    app = TestApp.recordingQueries(database.app(), new TestClock("2026-04-01T00:00:00Z"), QUERIES);
    store = app.get(CatalogStore.class);
  }

  @AfterAll
  static void stop() {
    app.close();
  }

  @BeforeEach
  void prepare() {
    Fixtures.clearBusinessData(owner);
    for (var code : List.of("BA001", "BA002", "KA001")) {
      Fixtures.item(owner, code, 3);
    }
    Fixtures.product(owner, "HT001", "BA001");
    Fixtures.product(owner, "HT002", "BA001", "BA002");
    Fixtures.product(owner, "HT003", "KA001");
    Fixtures.stop(owner, "item", "BA002");
  }

  @Test
  @DisplayName("単品と商品の一覧は、停止中を含めるかを選べ、件数と並ぶ場所もそれに合う")
  void listsWithOrWithoutStopped() {
    Fixtures.stop(owner, "product", "HT001");

    assertThat(store.listItems(false, 0, 50))
        .extracting(Item::itemCode)
        .containsExactly("BA001", "KA001");
    assertThat(store.listItems(true, 0, 50)).hasSize(3);
    assertThat(List.of(store.countItems(false), store.countItems(true))).containsExactly(2, 3);
    assertThat(List.of(store.positionOfItem(false, "KA001"), store.positionOfItem(true, "KA001")))
        .containsExactly(1, 2);
    assertThat(store.listProducts(false, 0, 50))
        .extracting(ProductRecord::productCode)
        .containsExactly("HT002", "HT003");
    assertThat(List.of(store.countProducts(false), store.countProducts(true)))
        .containsExactly(2, 3);
    assertThat(store.positionOfProduct(false, "HT002")).isZero();
  }

  @Test
  @DisplayName("仕入先の一覧は、停止中を含めるかを選べ、単品の数と、そのうち停止中の数を返す")
  void listsSuppliers() {
    Fixtures.supplier(owner, "S2", "青山生花");
    Fixtures.stop(owner, "supplier", "S2");

    assertThat(store.listSuppliers(false, 0, 50))
        .extracting(
            line -> line.supplier().supplierId(),
            SupplierSummary::itemCount,
            SupplierSummary::stoppedItemCount)
        .containsExactly(org.assertj.core.groups.Tuple.tuple("S1", 3, 1));
    assertThat(store.listSuppliers(true, 0, 50)).hasSize(2);
    assertThat(List.of(store.countSuppliers(false), store.countSuppliers(true)))
        .containsExactly(1, 2);
    // 並びは名称の順（青山生花、花の市場）か、その逆になる。停止中を除けば、残りは必ず先頭になる。
    assertThat(store.positionOfSupplier(false, "S1")).isZero();
  }

  @Test
  @DisplayName("注文できる商品は、商品も、構成のすべての単品も、停止していないものだけ")
  void readsOrderableProducts() {
    assertThat(store.readOrderableProducts())
        .extracting(ProductRecord::productCode)
        .containsExactly("HT001", "HT003");

    Fixtures.stop(owner, "product", "HT001");

    assertThat(store.readOrderableProducts())
        .extracting(ProductRecord::productCode)
        .containsExactly("HT003");
  }

  @Test
  @DisplayName("その単品を使う、停止していない商品を、コードの順に返す")
  void readsProductsUsingItem() {
    Fixtures.product(owner, "AA001", "BA001");
    Fixtures.stop(owner, "product", "HT002");

    assertThat(store.readActiveProductsUsing("BA001"))
        .extracting(ProductRecord::productCode)
        .containsExactly("AA001", "HT001");
  }

  @Test
  @DisplayName("仕入先を使う、停止していない単品の、初めの 1 つと残りの種類の数を返す")
  void findsItemsBlockingStop() {
    assertThat(store.findActiveItemsOf("S1")).contains(new ItemsInUse("BA001", "花 BA001", 1));

    Fixtures.stop(owner, "item", "BA001");
    Fixtures.stop(owner, "item", "KA001");

    assertThat(store.findActiveItemsOf("S1")).isEmpty();
  }

  @Test
  @DisplayName("単品の変更は、前と新しい仕入先を番号の順に押さえてから、単品を押さえる")
  void locksSuppliersBeforeItem() {
    Fixtures.supplier(owner, "S2", "青山生花");
    QUERIES.clear();

    app.get(Catalog.class)
        .changeItem(Actor.staff("sato", true), "BA001", 1, new ItemInput("バラ 赤", "S2", 3, 2, 100))
        .value();

    var locks = QUERIES.stream().filter(name -> name.startsWith("catalog.lock")).toList();
    assertThat(locks).containsExactly("catalog.lockSuppliers", "catalog.lockItem");
    assertThat(QUERIES.indexOf("catalog.lockItem"))
        .isLessThan(QUERIES.indexOf("catalog.updateItem"));
  }
}
