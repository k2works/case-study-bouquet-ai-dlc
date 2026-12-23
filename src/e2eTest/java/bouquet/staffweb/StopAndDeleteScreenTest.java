package bouquet.staffweb;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import bouquet.catalog.Catalog;
import bouquet.catalog.CatalogKind;
import bouquet.catalog.CatalogStatus;
import bouquet.catalog.ItemInput;
import bouquet.catalog.ProductInput;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedClass;
import org.junit.jupiter.params.provider.EnumSource;

@Tag("u2")
@DisplayName("停止、解除、削除の画面（S8、US1.4、F11 から F13、BR8）")
@ParameterizedClass(name = "{0}")
@EnumSource(ScreenTest.Engine.class)
class StopAndDeleteScreenTest extends ScreenTest {

  private static void addProduct(String code, String name, String... itemCodes) {
    var lines = Stream.of(itemCodes).map(item -> new ProductInput.Line(item, 2)).toList();
    app.get(Catalog.class)
        .registerProduct(SATO, code, new ProductInput(name, "", 3300, lines))
        .value();
  }

  private static void setActive(CatalogKind kind, String code, boolean isActive) {
    var catalog = app.get(Catalog.class);
    var version =
        switch (kind) {
          case SUPPLIER -> catalog.findSupplier(code).orElseThrow().version();
          case ITEM -> catalog.findItem(code).orElseThrow().version();
          case PRODUCT -> catalog.findProduct(code).orElseThrow().version();
        };
    app.get(CatalogStatus.class).setActive(SATO, kind, code, version, isActive).value();
  }

  @Test
  @DisplayName("単品を停止する前に、残っている数と消える商品を示し、停止すると一覧から消える（AC1.4.2、BR8.4、BR8.10）")
  void stopsItem() {
    var supplier = addSupplier("花の市場");
    addItem("BA001", "バラ 赤", supplier, 3);
    addItem("KA001", "カスミソウ", supplier, 3);
    addProduct("HT002", "記念日のブーケ", "BA001");
    addProduct("HT001", "春のブーケ", "BA001", "KA001");
    addCheckData();
    logIn();
    page.navigate("/basic-info/items");
    at("edit-BA001").click();

    at("stop").click();

    assertThat(page.locator("dialog h1, dialog h2")).hasText("BA001 を停止しますか");
    assertThat(at("confirmation")).containsText("BA001 バラ 赤");
    assertThat(at("confirmation")).containsText("在庫 180本 / 出荷前の受注 6件 / 入荷前の発注 4件");
    assertThat(at("confirmation")).containsText("注文画面から消える商品: 春のブーケ、記念日のブーケ");
    assertThat(at("confirm")).hasText("BA001 を停止する");
    at("confirm").click();

    assertThat(at("notice")).containsText("単品 BA001 を停止しました。");
    assertThat(at("row-BA001")).hasCount(0);
    assertThat(at("row-KA001")).containsText("使用中");
    at("tab-products").click();
    assertThat(at("row-HT001")).containsText("停止中の単品 BA001 を使うため、注文できません。");
  }

  @Test
  @DisplayName("「停止中も示す」を選ぶと、すぐに停止中も並び、直して戻っても選んだままになる（BR8.10、F12）")
  void showsStoppedAndResumes() {
    var supplier = addSupplier("花の市場");
    addItem("BA001", "バラ 赤", supplier, 3);
    setActive(CatalogKind.ITEM, "BA001", false);
    logIn();
    page.navigate("/basic-info/items");
    assertThat(at("row-BA001")).hasCount(0);
    assertThat(page.locator("main")).containsText("使用中の単品はありません。");

    at("includes-stopped").check();
    assertThat(page).hasURL(Pattern.compile("/basic-info/items\\?stopped=true"));
    assertThat(at("row-BA001")).containsText("停止中");
    at("edit-BA001").click();
    assertThat(at("stop")).hasCount(0);
    at("name").fill("バラ 真赤");
    save();
    assertThat(at("notice")).containsText("単品 BA001 を変更しました。");
    assertThat(at("includes-stopped")).isChecked();

    at("edit-BA001").click();
    at("resume").click();
    assertThat(at("notice")).containsText("単品 BA001 の停止を解除しました。");
    assertThat(at("row-BA001")).containsText("使用中");
  }

  @Test
  @DisplayName("使用中の単品がある仕入先は、理由だけを示し、実行のボタンを出さない（AC1.4.3、BR8.2）")
  void explainsWhySupplierCannotStop() {
    var supplier = addSupplier("花の市場");
    for (var i = 1; i <= 12; i++) {
      addItem("BA%03d".formatted(i), i == 1 ? "バラ 赤" : "花 " + i, supplier, 3);
    }
    setActive(CatalogKind.ITEM, "BA012", false);
    logIn();
    page.navigate("/basic-info/suppliers");
    assertThat(at("row-" + supplier)).containsText("単品 12種（停止中 1種）");
    at("edit-" + supplier).click();

    at("stop").click();
    assertThat(at("refusal"))
        .containsText("停止できません。この仕入先の単品が使用中です: BA001 バラ 赤、ほか 10種。先に単品を停止するか、仕入先を変えてください。");
    assertThat(at("confirm")).hasCount(0);
    at("cancel").click();

    for (var i = 1; i <= 11; i++) {
      setActive(CatalogKind.ITEM, "BA%03d".formatted(i), false);
    }
    at("stop").click();
    assertThat(at("confirmation")).containsText("花の市場");
    at("confirm").click();
    assertThat(at("notice")).containsText("仕入先 花の市場 を停止しました。");
  }

  @Test
  @DisplayName("仕入先が停止中の単品は解除できず、直し方を示す（BR8.3）")
  void explainsWhyItemCannotResume() {
    var supplier = addSupplier("花の市場");
    addItem("BA001", "バラ 赤", supplier, 3);
    setActive(CatalogKind.ITEM, "BA001", false);
    setActive(CatalogKind.SUPPLIER, supplier, false);
    logIn();
    page.navigate("/basic-info/items/BA001/edit?stopped=true");
    assertThat(page.locator("#supplierId option:checked")).hasText("花の市場（停止中）");

    at("resume").click();

    assertThat(at("refusal")).containsText("仕入先 花の市場 が停止中です。先に仕入先の停止を解除するか、仕入先を変えてください。");
  }

  @Test
  @DisplayName("商品を停止し、解除する。停止中の単品を使っていれば、まだ注文できないことを添える（AC1.4.5）")
  void stopsAndResumesProduct() {
    var supplier = addSupplier("花の市場");
    addItem("BA001", "バラ 赤", supplier, 3);
    addProduct("HT001", "春のブーケ", "BA001");
    logIn();
    page.navigate("/basic-info/products/HT001/edit?stopped=true");
    at("stop").click();
    assertThat(at("confirmation")).containsText("注文画面から消えます。受付済みの受注は、届け先に届くまで続けられます。");
    at("confirm").click();
    assertThat(at("notice")).containsText("商品 HT001 を停止しました。");
    assertThat(at("row-HT001")).containsText("停止中");

    setActive(CatalogKind.ITEM, "BA001", false);
    at("edit-HT001").click();
    assertThat(page.locator("[data-testid=recipe-item] option:checked").first())
        .hasText("BA001 バラ 赤（停止中）");
    at("resume").click();
    assertThat(at("notice")).containsText("商品 HT001 の停止を解除しました。停止中の単品 BA001 を使うため、まだ注文できません。");
  }

  @Test
  @DisplayName("使われていないものだけを削除でき、使われたものには削除を出さない（AC1.4.6、F13）")
  void deletesUnusedOnly() {
    var supplier = addSupplier("花の市場");
    addItem("BA001", "バラ 赤", supplier, 3);
    addItem("BA002", "バラ 白", supplier, 3);
    addProduct("HT001", "春のブーケ", "BA001");
    logIn();
    page.navigate("/basic-info/items/BA001/edit");
    assertThat(at("delete")).hasCount(0);
    assertThat(page.locator("main")).containsText("使われたことがあるため、削除できません。停止はできます。");

    page.navigate("/basic-info/items/BA002/edit");
    at("delete").click();
    assertThat(at("confirmation")).containsText("BA002 バラ 白");
    assertThat(at("confirmation")).containsText("元に戻せません");
    at("confirm").click();
    assertThat(at("notice")).containsText("単品 BA002 を削除しました。");
    assertThat(app.get(Catalog.class).findItem("BA002")).isEmpty();
    assertThat(at("row-BA001")).isVisible();
  }

  @Test
  @DisplayName("小窓を開いている間に使われたら削除を断り、変わっていたら先に変わったことを示す（BR8.7、NFR8）")
  void refusesWhenChangedMeanwhile() {
    var supplier = addSupplier("花の市場");
    addItem("BA001", "バラ 赤", supplier, 3);
    addItem("BA002", "バラ 白", supplier, 3);
    logIn();
    page.navigate("/basic-info/items/BA001/edit");
    at("delete").click();
    assertThat(at("confirm")).isVisible();
    addProduct("HT001", "春のブーケ", "BA001");
    at("confirm").click();
    assertThat(at("refusal")).containsText("受注、構成、発注、入荷に使われたことがあるため、削除できません。停止はできます。");

    page.navigate("/basic-info/items/BA002/edit");
    app.get(Catalog.class)
        .changeItem(SATO, "BA002", 1, new ItemInput("バラ 黄", supplier, 3, 2, 100))
        .value();
    at("stop").click();
    at("confirm").click();
    assertThat(at("refusal")).containsText("佐藤さんが 9:15 に変更しました。");
    assertThat(app.get(Catalog.class).findItem("BA002").orElseThrow().isActive()).isTrue();

    app.get(CatalogStatus.class).delete(SATO, CatalogKind.ITEM, "BA002", 2).value();
    page.navigate("/basic-info/items/BA002/stop");
    assertThat(page.locator("h1")).hasText("単品が見つかりません。");
    assertThat(at("to-list")).hasText("単品の一覧へ");
  }

  @Test
  @DisplayName("数を読めなければ、実行のボタンを出さず、もう一度読み込める（F11）")
  void hidesButtonWhenCountsAreUnknown() {
    addItem("BA001", "バラ 赤", addSupplier("花の市場"), 3);
    logIn();
    page.navigate("/basic-info/items/BA001/edit");
    var owner = database.asOwner();
    owner.sql("ALTER TABLE stock_lot RENAME TO stock_lot_away").update();
    try {
      at("stop").click();
      assertThat(at("refusal")).containsText("在庫と受注の数を読み込めませんでした。");
      assertThat(at("confirm")).hasCount(0);
    } finally {
      owner.sql("ALTER TABLE stock_lot_away RENAME TO stock_lot").update();
    }

    at("reload").click();

    assertThat(at("confirmation")).containsText("この単品を使う商品はありません。");
    assertThat(at("confirm")).isVisible();
  }

  @Test
  @DisplayName("新しい選択では、停止中の仕入先と単品を選べない（BR8.3、BR8.6）")
  void offersActiveChoicesOnly() {
    var active = addSupplier("花の市場");
    var stopped = addSupplier("やめた市場");
    setActive(CatalogKind.SUPPLIER, stopped, false);
    addItem("BA001", "バラ 赤", active, 3);
    addItem("BA002", "バラ 白", active, 3);
    setActive(CatalogKind.ITEM, "BA002", false);
    logIn();

    page.navigate("/basic-info/items/new");
    assertThat(page.locator("#supplierId option").allTextContents())
        .isEqualTo(List.of("選んでください", "花の市場"));
    page.navigate("/basic-info/products/new");
    assertThat(at("recipe-item").locator("option").allTextContents())
        .isEqualTo(List.of("選んでください", "BA001 バラ 赤"));
  }
}
