package bouquet.staffweb;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import bouquet.catalog.Catalog;
import bouquet.catalog.ItemInput;
import bouquet.catalog.ProductInput;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedClass;
import org.junit.jupiter.params.provider.EnumSource;

@Tag("u1")
@DisplayName("基本情報の画面（S8、US1.1 から US1.3、BR1、BR2）")
@ParameterizedClass(name = "{0}")
@EnumSource(ScreenTest.Engine.class)
class BasicInfoScreenTest extends ScreenTest {

  // ---- 一覧 ----

  @Test
  @DisplayName("何もないときは、先に登録するものと、そこへの道を示す")
  void guidesWhenEmpty() {
    logIn();
    page.navigate("/basic-info/suppliers");
    assertThat(at("empty")).hasText("仕入先がまだ登録されていません。単品を登録する前に、仕入先を追加してください。");

    page.navigate("/basic-info/items/new");
    assertThat(page.locator("main")).containsText("単品を登録する前に、仕入先を追加してください。");
    assertThat(at("save")).hasCount(0);
    at("go-first").click();
    assertThat(page).hasURL(Pattern.compile("/basic-info/suppliers"));

    page.navigate("/basic-info/products/new");
    assertThat(page.locator("main")).containsText("商品を登録する前に、単品を追加してください。");
    at("go-first").click();
    assertThat(page).hasURL(Pattern.compile("/basic-info/items"));
  }

  @Test
  @DisplayName("一覧に、決まった列を示す（AC1.1.1、NFR15.2）")
  void listsColumns() {
    var supplier = addSupplier("花の市場");
    addItem("BA001", "バラ 赤", supplier, 3);
    app.get(Catalog.class)
        .registerProduct(
            SATO,
            "HT001",
            new ProductInput("春のブーケ", "", 3300, List.of(new ProductInput.Line("BA001", 4))))
        .value();
    logIn();

    assertThat(at("row-HT001").locator("th, td"))
        .hasText(new String[] {"HT001", "春のブーケ", "3,300円", "バラ 赤 4本", "使用中", "直す"});
    at("tab-items").click();
    assertThat(at("row-BA001").locator("th, td"))
        .hasText(
            new Pattern[] {
              Pattern.compile("^BA001$"),
              Pattern.compile("^バラ 赤$"),
              Pattern.compile("花の市場\\s*03-1111-1111"),
              Pattern.compile("^\\s*使用中"),
              Pattern.compile("^\\s*直す"),
              Pattern.compile("在庫予定を見る")
            });
    at("tab-suppliers").click();
    assertThat(at("row-" + supplier).locator("th, td"))
        .hasText(new String[] {"花の市場", "03-1111-1111", "単品 1種", "使用中", "直す"});
  }

  @Test
  @DisplayName("切り替えは、矢印で移り Enter で開く。今の切り替えに位置が残る")
  void switchesTabsWithArrows() {
    logIn();
    at("tab-products").focus();
    page.keyboard().press("ArrowLeft");
    assertThat(focusedTestId()).isEqualTo("tab-shop-contact");
    page.keyboard().press("ArrowRight");
    page.keyboard().press("ArrowRight");
    assertThat(focusedTestId()).isEqualTo("tab-items");
    assertThat(page).hasURL(Pattern.compile("/basic-info/products"));
    page.keyboard().press("Enter");
    page.waitForURL("**/basic-info/items**");
    assertThat(at("tab-items")).hasAttribute("aria-selected", "true");
    assertThat(at("tab-items")).isFocused();
  }

  @Test
  @DisplayName("50 件を超えたらページに分け、移った後は一覧の見出しに位置を移す（BR1.8）")
  void dividesPages() {
    var supplier = addSupplier("花の市場");
    for (var i = 1; i <= 120; i++) {
      addItem("F%03d".formatted(i), "花 " + i, supplier, 3);
    }
    logIn();
    page.navigate("/basic-info/items");
    assertThat(at("paging")).hasAttribute("aria-label", "ページの移動");
    assertThat(at("count")).hasText("120件中 1〜50件");
    assertThat(at("previous")).hasAttribute("aria-disabled", "true");
    at("next").click();
    assertThat(at("count")).hasText("120件中 51〜100件");
    assertThat(page.locator("#list")).isFocused();
    assertThat(page.locator("tbody tr")).hasCount(50);

    page.navigate("/basic-info/items?page=99");
    assertThat(at("count")).hasText("120件中 101〜120件");
    assertThat(at("next")).hasAttribute("aria-disabled", "true");

    page.navigate("/basic-info/items?page=2");
    at("edit-F060").click();
    at("name").fill("花 変更");
    save();
    assertThat(at("row-F060")).containsText("花 変更");
    page.navigate("/basic-info/suppliers");
    assertThat(at("paging")).hasCount(0);
  }

  // ---- 登録 ----

  @Test
  @DisplayName("誤りをまとめて示し、まとめに位置を移し、入力を残す（BR1.2、NFR11.1）")
  void showsAllErrors() {
    addSupplier("花の市場");
    logIn();
    page.navigate("/basic-info/items/new");
    at("itemCode").fill("BA 001");
    at("name").fill("バラ 赤");
    at("supplierId").selectOption("花の市場");
    at("shelfLifeDays").fill("三");
    at("leadTimeDays").fill("2");
    at("purchaseUnit").fill("100");
    save();

    assertThat(page.locator(".error-summary h2")).hasText("2か所を直してください");
    assertThat(at("error-summary")).isFocused();
    assertThat(at("error-summary")).hasAttribute("role", "alert");
    assertThat(at("name")).hasValue("バラ 赤");
    assertThat(at("shelfLifeDays")).hasValue("三");
    assertThat(at("shelfLifeDays")).hasAttribute("aria-invalid", "true");
    assertThat(page.locator("#shelfLifeDays-error")).hasText("0 から 365 の整数で入れてください。");
    assertThat(page.locator(".error-summary a").nth(1)).hasText("品質維持可能日数: 0 から 365 の整数で入れてください。");
    page.locator(".error-summary a").nth(1).click();
    assertThat(at("shelfLifeDays")).isFocused();
  }

  @Test
  @DisplayName("欄を離れたときに、その欄だけを確かめる")
  void checksFieldWhenLeaving() {
    logIn();
    page.navigate("/basic-info/suppliers/new");
    at("name").focus();
    at("contact").focus();
    assertThat(page.locator("#name-error")).hasText("名称を入れてください。");
    assertThat(page.locator("#contact-error")).hasCount(0);
    at("name").fill("花の市場");
    at("contact").focus();
    assertThat(page.locator("#name-error")).hasCount(0);
    assertThat(at("name")).not().hasAttribute("aria-invalid", "true");
  }

  @Test
  @DisplayName("重なるコードは、使っている単品の名称を示して断る（BR1.4）")
  void rejectsDuplicateCode() {
    addItem("BA001", "バラ 赤", addSupplier("花の市場"), 3);
    logIn();
    page.navigate("/basic-info/items/new");
    at("itemCode").fill("ba001");
    at("name").fill("バラ 白");
    at("supplierId").selectOption("花の市場");
    at("shelfLifeDays").fill("3");
    at("leadTimeDays").fill("2");
    at("purchaseUnit").fill("100");
    save();
    assertThat(page.locator("#itemCode-error")).hasText("この単品コードは使われています: BA001 バラ 赤");
    assertThat(at("name")).hasValue("バラ 白");
  }

  @Test
  @DisplayName("商品の構成の行を足し、外し、行ごとに誤りを示す（AC1.3.2）")
  void editsRecipeLines() {
    var supplier = addSupplier("花の市場");
    addItem("BA001", "バラ 赤", supplier, 3);
    addItem("KA001", "カスミソウ", supplier, 3);
    logIn();
    page.navigate("/basic-info/products/new");
    at("productCode").fill("HT001");
    at("name").fill("春のブーケ");
    at("description").fill("1 行目\n2 行目");
    at("priceIncludingTax").fill("3300");
    at("recipe-item").selectOption("BA001 バラ 赤");
    at("recipe-quantity").fill("4");
    at("add-line").click();
    assertThat(at("recipe-item").nth(1)).isFocused();
    at("recipe-item").nth(1).selectOption("BA001 バラ 赤");
    at("recipe-quantity").nth(1).fill("0");
    save();
    assertThat(page.locator(".error-summary h2")).hasText("2か所を直してください");
    assertThat(page.locator(".error-summary")).containsText("同じ単品は 1行にまとめてください。");
    page.locator(".error-summary a").nth(1).click();
    assertThat(at("recipe-quantity").nth(1)).isFocused();

    at("remove-line").nth(0).click();
    assertThat(at("recipe-item")).hasCount(1);
    at("recipe-item").selectOption("KA001 カスミソウ");
    at("recipe-quantity").fill("2");
    save();
    assertThat(at("row-HT001")).containsText("カスミソウ 2本");
    at("edit-HT001").click();
    assertThat(at("description")).hasValue("1 行目\n2 行目");
    assertThat(page.locator("main")).containsText("変えても、受付済みの受注の構成と価格は変わりません");
  }

  @Test
  @DisplayName("保存のボタンを 2 回押しても、1 回だけ送り、保存中と示す")
  void submitsOnce() {
    logIn();
    page.navigate("/basic-info/suppliers/new");
    at("name").fill("花の市場");
    at("contact").fill("03-1111-1111");
    var posts = new java.util.concurrent.atomic.AtomicInteger();
    page.route(
        "**/suppliers/new",
        route -> {
          if (route.request().method().equals("POST")) {
            posts.incrementAndGet();
            // 1 回目の答えが返る前の見え方を確かめるため、止めたままにする。
            return;
          }
          route.resume();
        });
    // 送っている途中は Playwright が待つため、見え方は画面の中で読む。
    var shown =
        page.evaluate(
            """
            () => {
              const save = document.querySelector('[data-testid=save]');
              save.click();
              save.click();
              return [save.textContent, save.getAttribute('aria-busy')];
            }
            """);
    assertThat(shown).isEqualTo(List.of("記録しています", "true"));
    page.waitForTimeout(300);
    assertThat(posts.get()).isEqualTo(1);
  }

  // ---- 変更 ----

  @Test
  @DisplayName("コードは変えられず、値が同じなら「変更はありません。」と示す（BR1.6、AC1.2.4）")
  void changesItem() {
    addItem("BA001", "バラ 赤", addSupplier("花の市場"), 3);
    logIn();
    page.navigate("/basic-info/items");
    at("edit-BA001").click();
    assertThat(page.locator("h1")).hasText("単品を直す");
    assertThat(page.locator("main")).containsText("BA001");
    assertThat(at("itemCode")).hasCount(0);
    assertThat(page.locator("main")).containsText("変えても、入荷済みの分の期限は変わりません");
    save();
    assertThat(at("notice")).containsText("変更はありません。");

    at("edit-BA001").click();
    at("shelfLifeDays").fill("5");
    save();
    assertThat(at("notice")).containsText("単品 BA001 を変更しました。");
    assertThat(app.get(Catalog.class).findItem("BA001").orElseThrow().shelfLifeDays()).isEqualTo(5);
  }

  @Test
  @DisplayName("先に変わっていたら、変えた人と時刻、今の値と自分の値を並べて示す（BR1.5、NFR8）")
  void showsConflict() {
    var supplier = addSupplier("花の市場");
    addItem("BA001", "バラ 赤", supplier, 3);
    logIn();
    page.navigate("/basic-info/items/BA001/edit");
    app.get(Catalog.class)
        .changeItem(SATO, "BA001", 1, new ItemInput("バラ 真赤", supplier, 4, 2, 100))
        .value();
    at("name").fill("バラ 深紅");
    save();

    assertThat(at("conflict")).containsText("佐藤さんが 9:15 に変更しました。");
    assertThat(at("conflict")).hasAttribute("role", "alert");
    assertThat(at("conflict-name").locator("th, td"))
        .hasText(new String[] {"名称", "バラ 真赤", "バラ 深紅"});
    assertThat(at("conflict-shelfLifeDays").locator("th, td"))
        .hasText(new String[] {"品質維持可能日数", "4", "3"});
    at("start-over").click();
    assertThat(at("name")).hasValue("バラ 真赤");
    at("name").fill("バラ 深紅");
    save();
    assertThat(at("notice")).containsText("単品 BA001 を変更しました。");
  }

  @Test
  @DisplayName("ないものを直そうとしたら、見つからないことと、基本情報への道を示す")
  void showsNotFound() {
    logIn();
    page.navigate("/basic-info/items/NONE/edit");
    assertThat(page.locator("h1")).hasText("単品が見つかりません。");
    page.navigate("/basic-info/products/NONE/edit");
    assertThat(page.locator("h1")).hasText("商品が見つかりません。");
    page.navigate("/basic-info/suppliers/NONE/edit");
    assertThat(page.locator("h1")).hasText("仕入先が見つかりません。");
    page.getByText("基本情報へ").click();
    assertThat(page).hasURL(Pattern.compile("/basic-info/products"));
  }

  @Test
  @DisplayName("入力した文字を、画面の命令として動かさない（NFR3.4）")
  void escapesInput() {
    var name = "<img src=x onerror=alert(1)>";
    addItem("BA001", name, addSupplier("<b>市場</b>"), 3);
    logIn();
    page.navigate("/basic-info/items?saved=registered&code=BA001");
    assertThat(at("row-BA001")).containsText(name);
    assertThat(page.locator("main img")).hasCount(0);
    page.navigate("/basic-info/items?saved=registered&code=NONE");
    assertThat(at("notice")).hasCount(0);
  }
}
