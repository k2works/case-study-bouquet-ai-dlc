package bouquet.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bouquet.shared.Actor;
import bouquet.shared.Conflict;
import bouquet.shared.FieldError;
import bouquet.shared.Page;
import bouquet.shared.Result;
import bouquet.testing.Fixtures;
import bouquet.testing.LoggedOperation;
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
import org.springframework.dao.DataAccessException;

@Tag("u1")
@DisplayName("仕入先、単品、商品（US1.1、US1.2、US1.3、BR1、BR2、NFR8.1）")
class CatalogTest {
  private static final Actor SATO = Actor.staff("sato", true);
  private static final Actor ITO = Actor.staff("ito", false);
  private static final Instant NOW = Instant.parse("2026-04-06T00:20:00Z");

  private static TestDatabase database;
  private static TestApp app;
  private static Catalog catalog;

  @BeforeAll
  static void start() {
    database = TestDatabase.migrated();
    app = TestApp.withoutWeb(database.app(), new TestClock(NOW.toString()));
    catalog = app.get(Catalog.class);
  }

  @AfterAll
  static void stop() {
    app.close();
  }

  @BeforeEach
  void prepare() {
    Fixtures.clearBusinessData(database.asOwner());
    Fixtures.supplier(database.asOwner(), "S1", "花の市場");
  }

  // ---- 仕入先 ----

  @Test
  @DisplayName("仕入先を登録すると一覧に出て、連絡先を変えられる。記録には連絡先の値を残さない")
  void registersAndChangesSupplier() {
    var id = catalog.newSupplierId();
    var supplier =
        catalog.registerSupplier(SATO, id, new SupplierInput("青山生花", "03-2222-2222")).value();

    var changed =
        catalog
            .changeSupplier(
                ITO, id, supplier.version(), new SupplierInput("青山生花店", "aoyama@example.com"))
            .value();

    assertThat(changed.value().contact()).isEqualTo("aoyama@example.com");
    assertThat(changed.value().updatedBy()).isEqualTo("ito");
    assertThat(catalog.listSuppliers(1, false).items())
        .extracting(line -> line.supplier().name())
        .containsExactlyInAnyOrder("青山生花店", "花の市場");
    assertThat(operations())
        .containsExactly(
            new LoggedOperation("staff", "sato", "supplier.registered", id, "仕入先を登録した（名称: 青山生花）"),
            new LoggedOperation(
                "staff", "ito", "supplier.changed", id, "仕入先を変えた（名称: 青山生花 → 青山生花店、連絡先を変えた）"));
  }

  @Test
  @DisplayName("名称と連絡先が空なら、両方の直し方を一度に返し、何も保存しない")
  void rejectsEmptySupplier() {
    var result = catalog.registerSupplier(SATO, catalog.newSupplierId(), new SupplierInput("", ""));

    assertThat(result.refusal().fieldErrors())
        .containsExactly(
            new FieldError("name", "名称を入れてください。"),
            new FieldError("contact", "連絡先を入れてください。発注のときに使います。"));
    assertThat(operations()).isEmpty();
  }

  @Test
  @DisplayName("同じ追加のフォームを 2 回送っても 1 件だけ。違う内容なら断る")
  void registersSupplierOncePerForm() {
    var id = catalog.newSupplierId();
    var input = new SupplierInput("青山生花", "03-2222-2222");

    var results =
        Together.run(3, i -> catalog.registerSupplier(SATO, id, input).value().supplierId());

    assertThat(results).containsOnly(id);
    assertThat(catalog.listSuppliers(1, false).total()).isEqualTo(2);
    assertThat(operations()).hasSize(1);
    assertThat(
            catalog
                .registerSupplier(SATO, id, new SupplierInput("別の店", "03"))
                .refusal()
                .fieldErrors())
        .extracting(FieldError::message)
        .containsExactly("この仕入先は登録済みです。直すときは、一覧から直してください。");
  }

  // ---- 単品 ----

  @Test
  @DisplayName("単品を登録すると一覧に仕入先と並んで出て、仕入先に使われた印が付く")
  void registersItem() {
    var item = catalog.registerItem(SATO, "BA001", item("バラ 赤", 3, 2, 100)).value();

    assertThat(item.version()).isEqualTo(1);
    assertThat(catalog.listItems(1, false).items())
        .containsExactly(new Item("BA001", "バラ 赤", "S1", "花の市場", "03-1111-1111", 3, 2, 100, true));
    var supplier = catalog.findSupplier("S1").orElseThrow();
    assertThat(supplier.isUsed()).isTrue();
    assertThat(supplier.version()).isEqualTo(1);
    assertThat(operations())
        .extracting(LoggedOperation::content)
        .containsExactly("単品を登録した（名称: バラ 赤、仕入先: 花の市場、品質維持可能日数: 3、発注リードタイム: 2、購入単位数: 100）");
  }

  @Test
  @DisplayName("同じ単品コードは断り、使っているものの名称を返す。同じ名称は登録できる")
  void rejectsDuplicateItemCode() {
    catalog.registerItem(SATO, "BA001", item("バラ 赤", 3, 2, 100));

    var refusal = catalog.registerItem(SATO, "BA001", item("バラ 白", 3, 2, 100)).refusal();

    assertThat(refusal.reason()).isEqualTo(Catalog.DUPLICATE_CODE);
    assertThat(refusal.details()).isEqualTo(new DuplicateCode("BA001", "バラ 赤"));
    assertThat(catalog.registerItem(SATO, "BA002", item("バラ 赤", 3, 2, 100)).isDone()).isTrue();
  }

  @Test
  @DisplayName("単品の誤りは全部の項目について返し、入れられる範囲を示す")
  void rejectsInvalidItem() {
    var result =
        catalog.registerItem(SATO, "BA_001", new ItemInput("花".repeat(51), "NONE", -1, null, 0));

    assertThat(result.refusal().fieldErrors())
        .containsExactly(
            new FieldError("itemCode", "半角の英字、数字、ハイフンで、20文字までで入れてください。"),
            new FieldError("name", "50文字までで入れてください。"),
            new FieldError("supplierId", "仕入先を選んでください。"),
            new FieldError("shelfLifeDays", "0 から 365 の整数で入れてください。"),
            new FieldError("leadTimeDays", "0 から 365 の整数で入れてください。"),
            new FieldError("purchaseUnit", "1 から 10,000 の整数で入れてください。"));
    assertThat(catalog.registerItem(SATO, "A".repeat(21), item("花", 0, 0, 1)).isDone()).isFalse();
    assertThat(
            catalog
                .registerItem(SATO, "A".repeat(20), item("花".repeat(50), 0, 365, 10_000))
                .isDone())
        .isTrue();
    assertThat(catalog.registerItem(SATO, "B", item("花\u0000", 0, 0, 1)).isDone()).isFalse();
  }

  @Test
  @DisplayName("先にほかの人が変えていたら保存せず、変えた人、時刻、今の値を返す")
  void reportsConflict() {
    catalog.registerItem(SATO, "BA001", item("バラ 赤", 3, 2, 100));
    catalog.changeItem(ITO, "BA001", 1, item("バラ 紅", 3, 2, 100));

    var refusal = catalog.changeItem(SATO, "BA001", 1, item("バラ 朱", 3, 2, 100)).refusal();

    assertThat(refusal.reason()).isEqualTo("changed-by-other");
    var conflict = (Conflict) refusal.details();
    assertThat(conflict.changedBy()).isEqualTo("ito");
    assertThat(conflict.changedAt()).isEqualTo(NOW);
    assertThat(conflict.currentValue()).isEqualTo(catalog.findItem("BA001").orElseThrow());
    assertThat(catalog.findItem("BA001").orElseThrow().name()).isEqualTo("バラ 紅");
  }

  @Test
  @DisplayName("2 人が同時に変えても、先の 1 人だけが保存できる")
  void savesOnlyFirstChange() {
    catalog.registerItem(SATO, "BA001", item("バラ 赤", 3, 2, 100));

    var results =
        Together.run(
            2, i -> catalog.changeItem(SATO, "BA001", 1, item("バラ " + i, 3, 2, 100)).isDone());

    assertThat(results).containsExactlyInAnyOrder(true, false);
    assertThat(catalog.findItem("BA001").orElseThrow().version()).isEqualTo(2);
    assertThat(operations()).hasSize(2);
  }

  @Test
  @DisplayName("何も変えずに保存したら、版も記録も増やさない。ないものは変えられない")
  void ignoresSameValues() {
    catalog.registerItem(SATO, "BA001", item("バラ 赤", 3, 2, 100));

    var same = catalog.changeItem(ITO, "BA001", 1, item("バラ 赤", 3, 2, 100)).value();

    assertThat(same.isChanged()).isFalse();
    assertThat(same.value().version()).isEqualTo(1);
    assertThat(operations()).hasSize(1);
    assertThat(catalog.changeItem(SATO, "NONE", 1, item("花", 3, 2, 100)).refusal().reason())
        .isEqualTo("not-found");
  }

  // ---- 商品 ----

  @Test
  @DisplayName("商品を登録すると、構成の単品に使われた印が付く。変えると、前と後の値を記録する")
  void registersAndChangesProduct() {
    registerTwoItems();
    catalog.registerProduct(SATO, "HT001", product(3300, line("BA001", 4), line("KA001", 2)));

    catalog.changeProduct(SATO, "HT001", 1, product(3500, line("KA001", 2), line("BA001", 5)));

    var product = catalog.findProduct("HT001").orElseThrow();
    assertThat(product.recipe())
        .containsExactly(new RecipeLine("KA001", 2), new RecipeLine("BA001", 5));
    assertThat(product.version()).isEqualTo(2);
    assertThat(catalog.findItem("KA001").orElseThrow().isUsed()).isTrue();
    assertThat(operations().subList(2, 4))
        .extracting(LoggedOperation::content)
        .containsExactly(
            "商品を登録した（名称: 春のブーケ、説明: 明るい色、税込価格: 3,300円、構成: BA001 4本・KA001 2本）",
            "商品を変えた（税込価格: 3,300円 → 3,500円、構成: BA001 4本・KA001 2本 → KA001 2本・BA001 5本）");
  }

  @Test
  @DisplayName("構成が空、本数が範囲の外、登録のない単品、同じ単品の 2 行は、場所ごとに直し方を返す")
  void rejectsInvalidRecipe() {
    registerTwoItems();

    assertThat(errorsOf(product(0))).containsExactly(new FieldError("recipe", "単品を 1種類以上入れてください。"));
    assertThat(
            errorsOf(
                product(
                    0, line("BA001", 0), line("NONE", 1), line("KA001", 1000), line("KA001", 1))))
        .containsExactly(
            new FieldError("recipe[0].quantity", "1 から 999 の整数で入れてください。"),
            new FieldError("recipe[1].itemCode", "登録されている単品を選んでください。"),
            new FieldError("recipe[2].quantity", "1 から 999 の整数で入れてください。"),
            new FieldError("recipe[3].itemCode", "同じ単品は 1行にまとめてください。"));
    var others = new ProductInput("", "花".repeat(501), 1_000_001, List.of(line("BA001", 999)));
    assertThat(errorsOf(others))
        .extracting(FieldError::field)
        .containsExactly("name", "description", "priceIncludingTax");
  }

  // ---- 共通 ----

  @Test
  @DisplayName("記録を残せなければ、登録も行わない")
  void registersNothingWithoutEntry() {
    database.asOwner().sql("REVOKE INSERT ON operation_entry FROM bouquet_app").update();
    try {
      assertThatThrownBy(() -> catalog.registerItem(SATO, "BA001", item("バラ 赤", 3, 2, 100)))
          .isInstanceOf(DataAccessException.class);
    } finally {
      database.asOwner().sql("GRANT INSERT ON operation_entry TO bouquet_app").update();
    }

    assertThat(catalog.findItem("BA001")).isEmpty();
    assertThat(catalog.findSupplier("S1").orElseThrow().isUsed()).isFalse();
  }

  @Test
  @DisplayName("一覧は 50 件ずつ。ない番号のページは最後のページになり、登録したものがあるページも分かる")
  void dividesList() {
    for (var i = 1; i <= 51; i++) {
      Fixtures.item(database.asOwner(), "I%03d".formatted(i), 3);
    }

    var first = catalog.listItems(1, false);
    assertThat(first.items()).hasSize(50);
    assertThat(first.total()).isEqualTo(51);
    assertThat(List.of(first.hasPrevious(), first.hasNext())).containsExactly(false, true);
    assertThat(catalog.listItems(0, false)).isEqualTo(first);
    var last = catalog.listItems(99, false);
    assertThat(last.items()).extracting(Item::itemCode).containsExactly("I051");
    assertThat(last.number()).isEqualTo(2);
    assertThat(List.of(catalog.pageOfItem("I050", false), catalog.pageOfItem("I051", false)))
        .containsExactly(1, 2);
    assertThat(catalog.listProducts(1, false))
        .isEqualTo(new Page<ProductRecord>(List.of(), 0, 0, 50));
  }

  @Test
  @DisplayName("ほかの部品には、頼まれたものだけを、版を付けずに返す（K4）")
  void readsForOtherParts() {
    registerTwoItems();
    catalog.registerProduct(SATO, "HT001", product(3300, line("BA001", 4)));

    assertThat(catalog.getItems(List.of("KA001", "NONE")))
        .extracting(Item::itemCode)
        .containsExactly("KA001");
    assertThat(catalog.getItems(null)).extracting(Item::itemCode).containsExactly("BA001", "KA001");
    assertThat(catalog.getItems(List.of())).isEmpty();
    assertThat(catalog.getProducts(null))
        .containsExactly(
            new Product(
                "HT001",
                "春のブーケ",
                "明るい色",
                3300,
                List.of(new RecipeLine("BA001", 4)),
                null,
                null,
                true));
  }

  private static void registerTwoItems() {
    catalog.registerItem(SATO, "BA001", item("バラ 赤", 3, 2, 100));
    catalog.registerItem(SATO, "KA001", item("カスミソウ", 5, 2, 100));
  }

  private static ItemInput item(String name, int shelfLife, int leadTime, int unit) {
    return new ItemInput(name, "S1", shelfLife, leadTime, unit);
  }

  private static ProductInput product(int price, ProductInput.Line... lines) {
    return new ProductInput("春のブーケ", "明るい色", price, List.of(lines));
  }

  private static ProductInput.Line line(String code, int quantity) {
    return new ProductInput.Line(code, quantity);
  }

  private static List<FieldError> errorsOf(ProductInput input) {
    Result<ProductRecord> result = catalog.registerProduct(SATO, "HT001", input);
    return result.refusal().fieldErrors();
  }

  private static List<LoggedOperation> operations() {
    return LoggedOperation.readAll(database.asOwner());
  }
}
