package bouquet.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bouquet.shared.Actor;
import bouquet.shared.Conflict;
import bouquet.shared.FieldError;
import bouquet.shared.Refusal;
import bouquet.shared.Result;
import bouquet.stockplanning.NewLot;
import bouquet.stockplanning.StockLot;
import bouquet.stockplanning.StockPlanning;
import bouquet.testing.Fixtures;
import bouquet.testing.LoggedOperation;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import bouquet.testing.Together;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;

@Tag("u2")
@DisplayName("仕入先、単品、商品の停止、解除、削除（US1.4、BR8、NFR7.3、NFR7.5、NFR8.2）")
class CatalogStatusTest {
  private static final Actor SATO = Actor.staff("sato", true);
  private static final Actor ITO = Actor.staff("ito", false);
  private static final int TIMES = 50;

  private static JdbcClient owner;
  private static TestApp app;
  private static Catalog catalog;
  private static CatalogStatus status;

  @BeforeAll
  static void start() {
    var database = TestDatabase.migrated();
    owner = database.asOwner();
    app = TestApp.withoutWeb(database.app(), new TestClock("2026-04-06T00:20:00Z"));
    catalog = app.get(Catalog.class);
    status = app.get(CatalogStatus.class);
  }

  @AfterAll
  static void stop() {
    app.close();
  }

  /** 仕入先 S1 の単品 BA001 を使う商品 HT001 と、どこにも使われていない 3 つを入れる。 */
  @BeforeEach
  void prepare() {
    Fixtures.clearBusinessData(owner);
    Fixtures.item(owner, "BA001", 3);
    Fixtures.item(owner, "FREE", 3);
    Fixtures.supplier(owner, "S2", "青山生花");
    Fixtures.product(owner, "HT001", "BA001");
    owner.sql("UPDATE supplier SET is_used = true WHERE supplier_id = 'S1'").update();
    owner.sql("UPDATE item SET is_used = true WHERE item_code = 'BA001'").update();
  }

  // ---- 停止と解除 ----

  @ParameterizedTest
  @EnumSource(CatalogKind.class)
  @DisplayName("停止すると版が進み、名称とともに記録に残る。解除すると元に戻る")
  void stopsAndResumes(CatalogKind kind) {
    var code = freeCode(kind);

    var stopped = status.setActive(SATO, kind, code, 1, false).value();

    assertThat(stopped.isChanged()).isTrue();
    assertThat(stateOf(kind, code)).isEqualTo("停止中 2 sato");
    var resumed = status.setActive(ITO, kind, code, 2, true).value();
    assertThat(resumed.isChanged()).isTrue();
    assertThat(stateOf(kind, code)).isEqualTo("使用中 3 ito");
    var name = resumed.value().name();
    var label =
        switch (kind) {
          case SUPPLIER -> "仕入先";
          case ITEM -> "単品";
          case PRODUCT -> "商品";
        };
    var prefix = kind.name().toLowerCase(java.util.Locale.ROOT);
    assertThat(operations())
        .containsExactly(
            new LoggedOperation(
                "staff", "sato", prefix + ".stopped", code, label + "を停止した（名称: " + name + "）"),
            new LoggedOperation(
                "staff", "ito", prefix + ".resumed", code, label + "の停止を解除した（名称: " + name + "）"));
  }

  @Test
  @DisplayName("版が違えば、変えた人と今の値を返して断る。版が同じで同じ状態なら、何も変えず記録もしない")
  void checksVersion() {
    status.setActive(ITO, CatalogKind.ITEM, "BA001", 1, false).value();

    var refusal = status.setActive(SATO, CatalogKind.ITEM, "BA001", 1, false).refusal();
    var same = status.setActive(SATO, CatalogKind.ITEM, "BA001", 2, false).value();

    assertThat(refusal.reason()).isEqualTo(Refusal.CHANGED_BY_OTHER);
    var conflict = (Conflict) refusal.details();
    assertThat(conflict.changedBy()).isEqualTo("ito");
    assertThat(((ItemRecord) conflict.currentValue()).isActive()).isFalse();
    assertThat(same.isChanged()).isFalse();
    assertThat(stateOf(CatalogKind.ITEM, "BA001")).isEqualTo("停止中 2 ito");
    assertThat(operations()).hasSize(1);
    assertThat(status.setActive(SATO, CatalogKind.PRODUCT, "NONE", 1, false).refusal().reason())
        .isEqualTo(Refusal.NOT_FOUND);
    assertThat(status.delete(SATO, CatalogKind.SUPPLIER, "S2", 9).refusal().reason())
        .isEqualTo(Refusal.CHANGED_BY_OTHER);
  }

  @Test
  @DisplayName("使用中の単品がある仕入先は停止できず、初めの 1 つと残りの数を返す。単品を停止すれば停止できる")
  void keepsSupplierInUse() {
    var refusal = status.setActive(SATO, CatalogKind.SUPPLIER, "S1", 1, false).refusal();

    assertThat(refusal.reason()).isEqualTo(CatalogStatus.SUPPLIER_IN_USE);
    assertThat(refusal.details()).isEqualTo(new ItemsInUse("BA001", "花 BA001", 1));
    assertThat(status.findActiveItemsOf("S1")).contains(new ItemsInUse("BA001", "花 BA001", 1));
    assertThat(stateOf(CatalogKind.SUPPLIER, "S1")).isEqualTo("使用中 1 sato");

    status.setActive(SATO, CatalogKind.ITEM, "BA001", 1, false).value();
    status.setActive(SATO, CatalogKind.ITEM, "FREE", 1, false).value();
    assertThat(status.setActive(SATO, CatalogKind.SUPPLIER, "S1", 1, false).isDone()).isTrue();
  }

  @Test
  @DisplayName("停止中の仕入先は、新しく選べない。停止中の単品が、同じ仕入先のまま直すことはできる")
  void rejectsStoppedSupplier() {
    Fixtures.stop(owner, "supplier", "S2");
    var message = new FieldError("supplierId", "この仕入先は停止中です。別の仕入先を選んでください。");

    assertThat(errorsOf(catalog.registerItem(SATO, "NEW", item("花", "S2"))))
        .containsExactly(message);
    assertThat(errorsOf(catalog.changeItem(SATO, "FREE", 1, item("花", "S2"))))
        .containsExactly(message);

    Fixtures.stop(owner, "item", "FREE");
    owner.sql("UPDATE item SET supplier_id = 'S2' WHERE item_code = 'FREE'").update();
    assertThat(catalog.changeItem(SATO, "FREE", 1, item("新しい名前", "S2")).isDone()).isTrue();
    assertThat(catalog.findItem("FREE").orElseThrow().isActive()).isFalse();

    var refusal = status.setActive(SATO, CatalogKind.ITEM, "FREE", 2, true).refusal();
    assertThat(refusal.reason()).isEqualTo(CatalogStatus.SUPPLIER_STOPPED);
    assertThat(((SupplierRecord) refusal.details()).name()).isEqualTo("青山生花");
  }

  @Test
  @DisplayName("停止中の単品は、新しく構成に加えられない。前から入っていれば、残したまま本数も変えられる")
  void rejectsStoppedItemInRecipe() {
    Fixtures.stop(owner, "item", "BA001");
    var message = "BA001 は停止中のため、加えられません。";

    assertThat(errorsOf(catalog.registerProduct(SATO, "HT002", product("BA001", 4))))
        .containsExactly(new FieldError("recipe[0].itemCode", message));
    assertThat(catalog.changeProduct(SATO, "HT001", 1, product("BA001", 4)).isDone()).isTrue();
    assertThat(catalog.changeProduct(SATO, "HT001", 2, product("FREE", 1)).isDone()).isTrue();
    assertThat(errorsOf(catalog.changeProduct(SATO, "HT001", 3, product("BA001", 4))))
        .containsExactly(new FieldError("recipe[0].itemCode", message));
  }

  @Test
  @DisplayName("注文できる商品は、停止と解除のたびに変わる。単品を使う商品も読める（K4）")
  void listsOrderableProducts() {
    assertThat(catalog.listOrderableProducts())
        .extracting(Product::productCode)
        .containsExactly("HT001");
    assertThat(catalog.getActiveProductsUsing("BA001"))
        .extracting(Product::productCode)
        .containsExactly("HT001");

    status.setActive(SATO, CatalogKind.ITEM, "BA001", 1, false).value();
    assertThat(catalog.listOrderableProducts()).isEmpty();

    status.setActive(SATO, CatalogKind.ITEM, "BA001", 2, true).value();
    status.setActive(SATO, CatalogKind.PRODUCT, "HT001", 1, false).value();
    assertThat(catalog.listOrderableProducts()).isEmpty();
    assertThat(catalog.getActiveProductsUsing("BA001")).isEmpty();
  }

  // ---- 削除 ----

  @ParameterizedTest
  @EnumSource(CatalogKind.class)
  @DisplayName("使われていないものは、停止中でも削除でき、何を消したかが記録に残る")
  void deletesUnused(CatalogKind kind) {
    var code = freeCode(kind);
    status.setActive(SATO, kind, code, 1, false).value();

    status.delete(SATO, kind, code, 2).value();

    assertThat(stateOf(kind, code)).isEqualTo("なし");
    var deleted = operations().getLast();
    assertThat(deleted.operationKind()).endsWith(".deleted");
    assertThat(deleted.content()).contains("を削除した（名称: ");
    assertThat(status.delete(SATO, kind, code, 2).refusal().reason()).isEqualTo(Refusal.NOT_FOUND);
  }

  @Test
  @DisplayName("一度でも使われたものは、今は使われていなくても削除できない")
  void keepsUsed() {
    status.delete(SATO, CatalogKind.PRODUCT, "HT001", 1).value();

    for (var used : List.of(CatalogKind.SUPPLIER, CatalogKind.ITEM)) {
      var refusal =
          status.delete(SATO, used, used == CatalogKind.ITEM ? "BA001" : "S1", 1).refusal();
      assertThat(refusal.reason()).isEqualTo(CatalogStatus.IN_USE);
    }
    assertThat(stateOf(CatalogKind.ITEM, "BA001")).isEqualTo("使用中 1 sato");
  }

  @Test
  @DisplayName("商品を削除すると、構成が消え、写真が外れる")
  void detachesPhotoOfDeletedProduct() {
    var photoId = "a".repeat(32);
    app.get(PhotoStore.class)
        .insertPhoto(photoId, PhotoFormat.JPEG, java.time.Instant.parse("2026-04-01T00:00:00Z"));
    owner.sql("UPDATE product SET photo = :id").param("id", photoId).update();

    status.delete(SATO, CatalogKind.PRODUCT, "HT001", 1).value();

    assertThat(count("product_recipe_line")).isZero();
    assertThat(
            owner
                .sql("SELECT detached_at = '2026-04-06T00:20:00Z' FROM product_photo")
                .query(Boolean.class)
                .single())
        .isTrue();
  }

  @Test
  @DisplayName("削除したものと同じコードで登録でき、版 1、使われた印なしの新しいものになる")
  void registersDeletedCodeAgain() {
    status.delete(SATO, CatalogKind.ITEM, "FREE", 1).value();

    var again = catalog.registerItem(ITO, "FREE", item("新しい花", "S1")).value();

    assertThat(List.of(again.version(), again.isUsed(), again.name()))
        .containsExactly(1, false, "新しい花");
  }

  // ---- 途中の失敗と、同時の操作 ----

  @ParameterizedTest
  @EnumSource(CatalogKind.class)
  @DisplayName("記録を残せなければ、停止も、解除も、削除も行わない")
  void changesNothingWithoutEntry(CatalogKind kind) {
    var code = freeCode(kind);
    var before = stateOf(kind, code);
    owner.sql("REVOKE INSERT ON operation_entry FROM bouquet_app").update();
    try {
      assertThatThrownBy(() -> status.setActive(SATO, kind, code, 1, false))
          .isInstanceOf(DataAccessException.class);
      assertThatThrownBy(() -> status.delete(SATO, kind, code, 1))
          .isInstanceOf(DataAccessException.class);
      assertThat(stateOf(kind, code)).isEqualTo(before);

      owner.sql("GRANT INSERT ON operation_entry TO bouquet_app").update();
      status.setActive(SATO, kind, code, 1, false).value();
      owner.sql("REVOKE INSERT ON operation_entry FROM bouquet_app").update();
      assertThatThrownBy(() -> status.setActive(SATO, kind, code, 2, true))
          .isInstanceOf(DataAccessException.class);
    } finally {
      owner.sql("GRANT INSERT ON operation_entry TO bouquet_app").update();
    }

    assertThat(stateOf(kind, code)).isEqualTo("停止中 2 sato");
    assertThat(count("product_recipe_line")).isEqualTo(1);
  }

  @Test
  @DisplayName("仕入先の停止と、その仕入先の単品の登録が同時でも、停止中の仕入先を使用中の単品が指さない")
  void keepsSupplierRuleTogether() {
    for (var i = 0; i < TIMES; i++) {
      var code = "N" + i;
      var supplierId = "T" + i;
      Fixtures.supplier(owner, supplierId, "同時の市場");
      var results =
          Together.run(
              2,
              n ->
                  n == 0
                      ? status.setActive(SATO, CatalogKind.SUPPLIER, supplierId, 1, false).isDone()
                      : catalog.registerItem(ITO, code, item("花", supplierId)).isDone());
      assertThat(results).containsExactlyInAnyOrder(true, false);
    }
    assertThat(
            countOf(
                "item i JOIN supplier s USING (supplier_id) WHERE i.is_active AND NOT s.is_active"))
        .isZero();
  }

  @Test
  @DisplayName("単品の削除と、その単品を使う商品の登録が同時でも、どちらか先の方だけが成り立つ")
  void keepsRecipeTogether() {
    for (var i = 0; i < TIMES; i++) {
      var code = "D" + i;
      Fixtures.item(owner, code, 3);
      var results =
          Together.run(
              2,
              n ->
                  n == 0
                      ? status.delete(SATO, CatalogKind.ITEM, code, 1).isDone()
                      : catalog.registerProduct(ITO, "P" + code, product(code, 1)).isDone());
      assertThat(results).containsExactlyInAnyOrder(true, false);
    }
  }

  @Test
  @DisplayName("単品の削除と、その単品の在庫の登録が同時でも、どちらか先の方だけが成り立つ")
  void keepsStockTogether() {
    var planning = app.get(StockPlanning.class);
    for (var i = 0; i < TIMES; i++) {
      var code = "L" + i;
      Fixtures.item(owner, code, 3);
      var lot = new NewLot(code, LocalDate.parse("2026-04-06"), 10, StockLot.Origin.INITIAL, null);
      var results =
          Together.run(
              2,
              n ->
                  n == 0
                      ? status.delete(SATO, CatalogKind.ITEM, code, 1).isDone()
                      : planning.receiveLot(Actor.system("test"), lot).isDone());
      assertThat(results).containsExactlyInAnyOrder(true, false);
      assertThat(countOf("item WHERE item_code = '" + code + "'"))
          .isEqualTo(countOf("stock_lot WHERE item_code = '" + code + "'"));
    }
  }

  @Test
  @DisplayName("単品の停止と、その単品を使う商品の登録が同時でも、動けなくならず、記録と合う")
  void stopsItemWhileUsed() {
    for (var i = 0; i < TIMES; i++) {
      var code = "U" + i;
      Fixtures.item(owner, code, 3);
      var results =
          Together.run(
              2,
              n ->
                  n == 0
                      ? status.setActive(SATO, CatalogKind.ITEM, code, 1, false).isDone()
                      : catalog.registerProduct(ITO, "P" + code, product(code, 1)).isDone());
      assertThat(results.getFirst()).isEqualTo(true);
      assertThat(results.getLast()).isInstanceOf(Boolean.class);
    }
    assertThat(catalog.listOrderableProducts())
        .extracting(Product::productCode)
        .containsExactly("HT001");
  }

  @Test
  @DisplayName("2 人が同時に同じものを削除しても、1 人だけが削除でき、記録も 1 件だけ")
  void deletesOnce() {
    var results = Together.run(2, i -> status.delete(SATO, CatalogKind.ITEM, "FREE", 1).isDone());

    assertThat(results).containsExactlyInAnyOrder(true, false);
    assertThat(operations()).hasSize(1);
  }

  @Test
  @DisplayName("単品を 2 つの仕入先の間で入れ替える変更と、仕入先の停止が同時でも、動けなくならない")
  void neverDeadlocks() {
    Fixtures.supplier(owner, "S3", "東の市場");
    for (var i = 0; i < TIMES; i++) {
      var version = catalog.findItem("FREE").orElseThrow().version();
      var other = catalog.findItem("BA001").orElseThrow().version();
      var to = i % 2 == 0 ? "S3" : "S1";
      var back = i % 2 == 0 ? "S1" : "S3";
      var results =
          Together.run(
              3,
              n ->
                  switch (n) {
                    case 0 -> catalog.changeItem(SATO, "FREE", version, item("花", to)).isDone();
                    case 1 -> catalog.changeItem(ITO, "BA001", other, item("花", back)).isDone();
                    default ->
                        status.setActive(SATO, CatalogKind.SUPPLIER, "S1", 1, false).isDone();
                  });
      assertThat(results).allSatisfy(result -> assertThat(result).isInstanceOf(Boolean.class));
      if (Boolean.TRUE.equals(results.getLast())) {
        owner
            .sql("UPDATE supplier SET is_active = true, version = 1 WHERE supplier_id = 'S1'")
            .update();
      }
    }
  }

  // ---- 道具 ----

  private static String freeCode(CatalogKind kind) {
    return switch (kind) {
      case SUPPLIER -> "S2";
      case ITEM -> "FREE";
      case PRODUCT -> "HT001";
    };
  }

  private static String stateOf(CatalogKind kind, String code) {
    var found =
        switch (kind) {
          case SUPPLIER -> catalog.findSupplier(code);
          case ITEM -> catalog.findItem(code);
          case PRODUCT -> catalog.findProduct(code);
        };
    return found
        .map(CatalogRecord.class::cast)
        .map(value ->
            (value.isActive() ? "使用中 " : "停止中 ") + value.version() + " " + value.updatedBy())
        .orElse("なし");
  }

  private static ItemInput item(String name, String supplierId) {
    return new ItemInput(name, supplierId, 3, 2, 100);
  }

  private static ProductInput product(String itemCode, int quantity) {
    return new ProductInput("春のブーケ", "", 3300, List.of(new ProductInput.Line(itemCode, quantity)));
  }

  private static List<FieldError> errorsOf(Result<?> result) {
    return result.refusal().fieldErrors();
  }

  private static int count(String table) {
    return countOf(table);
  }

  private static int countOf(String from) {
    return owner.sql("SELECT count(*) FROM " + from).query(Integer.class).single();
  }

  private static List<LoggedOperation> operations() {
    return LoggedOperation.readAll(owner);
  }
}
