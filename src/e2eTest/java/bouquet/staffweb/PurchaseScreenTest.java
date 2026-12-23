package bouquet.staffweb;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import bouquet.purchasing.NewPurchase;
import bouquet.purchasing.Purchasing;
import bouquet.stockplanning.ItemQuantity;
import bouquet.stockplanning.StockPlanning;
import com.deque.html.axecore.playwright.AxeBuilder;
import java.time.LocalDate;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedClass;
import org.junit.jupiter.params.provider.EnumSource;

@Tag("u4")
@DisplayName("発注と入荷の画面（S4、S5、S2、US4.1 から US4.5、US4.7、US3.4、NFR11.8、NFR11.9）")
@ParameterizedClass(name = "{0}")
@EnumSource(ScreenTest.Engine.class)
class PurchaseScreenTest extends ScreenTest {
  private static final LocalDate TODAY = LocalDate.of(2026, 4, 1);

  private static void items() {
    var supplier = addSupplier("花の市場");
    addItem("BA001", "バラ 赤", supplier, 3);
  }

  private static String order(int key, LocalDate expected) {
    return app.get(Purchasing.class)
        .record(SATO, new NewPurchase("BA001", 100, null, expected, "%032x".formatted(key)))
        .value()
        .purchaseNumber();
  }

  private void assertAccessible(String state) {
    var violations =
        new AxeBuilder(page)
            .withTags(List.of("wcag2a", "wcag2aa", "wcag21a", "wcag21aa", "best-practice"))
            .analyze()
            .getViolations();
    org.assertj.core.api.Assertions.assertThat(violations)
        .as(state)
        .extracting(rule -> rule.getId() + ": " + rule.getNodes().getFirst().getHtml())
        .isEmpty();
  }

  @Test
  @DisplayName("発注を記録する。余りと廃棄の見込みが入力のあとに出て、結果の画面に仕入先と連絡先が出る")
  void recordsPurchase() {
    items();
    logIn();
    page.navigate("/purchases");
    page.getByLabel("単品 (必須)").selectOption("BA001");
    field("必要な本数 (必須)").fill("120");
    page.getByLabel("入荷予定日 (必須)").fill("2026-04-10");
    assertThat(at("preview-ordered")).containsText("200 本");
    assertThat(at("preview-waste")).isVisible();

    at("record").click();

    assertThat(at("contact")).containsText("花の市場");
    assertThat(at("contact")).containsText("03-1111-1111");
    assertThat(at("contact")).containsText("人が連絡してください");
    assertAccessible("記録の結果");
    at("back").click();
    assertThat(at("order-P000001")).containsText("入荷待ち");
  }

  @Test
  @DisplayName("取り消しの確かめの小窓は、やめるに位置を置き、Esc で閉じ、確かめたときだけ取り消す")
  void cancelsInDialog() {
    items();
    order(1, TODAY.plusDays(5));
    logIn();
    page.navigate("/purchases");
    var cancel = at("cancel").first();
    cancel.focus();
    page.keyboard().press("Enter");
    var dialog = page.locator("dialog[open]");
    assertThat(dialog).isVisible();
    assertThat(dialog).containsText("仕入先へは人が連絡してください");
    assertThat(at("cancel").last()).isFocused();
    page.keyboard().press("Escape");
    assertThat(dialog).hasCount(0);
    assertThat(at("order-P000001")).containsText("入荷待ち");

    cancel.click();
    at("confirm").click();
    assertThat(page.locator(".notice")).containsText("取り消しました");
    assertThat(at("order-P000001")).containsText("取り消し");
  }

  @Test
  @DisplayName("JavaScript がなくても、取り消しの確かめの画面から取り消せる")
  void cancelsWithoutJavaScript() {
    items();
    order(1, TODAY.plusDays(5));
    useContext(contextOptions().setJavaScriptEnabled(false));
    logIn();
    page.navigate("/purchases/P000001/cancel");
    assertThat(at("confirmation")).containsText("仕入先へは人が連絡してください");
    at("confirm").click();
    assertThat(page.locator(".notice")).containsText("取り消しました");
  }

  @Test
  @DisplayName("入荷を記録し、予定との差を示す。入荷予定日は確かめの小窓で変える")
  void receivesAndChangesArrival() {
    items();
    order(1, TODAY.plusDays(5));
    order(2, TODAY.plusDays(6));
    logIn();
    page.navigate("/receipts");
    at("new-date").nth(1).fill("2026-04-12");
    at("change-arrival").nth(1).click();
    assertThat(page.locator("dialog[open]")).containsText("新しい入荷予定日");
    at("confirm").click();
    assertThat(page.locator(".notice")).containsText("入荷予定日を 4月12日");

    at("receive").first().click();
    field("入荷した本数 (必須)").fill("90");
    at("record").click();
    assertThat(at("difference")).containsText("10 本少ない");
    assertThat(at("comparison")).isVisible();
    assertAccessible("入荷の結果");
  }

  @Test
  @DisplayName("今日の作業の不足の行から、不足の単品と本数と日を引き継いで発注の入力を開く")
  void startsPurchaseFromShortage() {
    items();
    app.get(StockPlanning.class)
        .putPlannedUses(
            "J-1", LocalDate.parse("2026-04-10"), List.of(new ItemQuantity("BA001", 150)))
        .value();
    logIn();
    page.navigate("/today");
    page.getByText("この不足から発注する").first().click();
    assertThat(page).hasURL(Pattern.compile("/purchases\\?item=BA001"));
    assertThat(page.getByLabel("単品 (必須)")).hasValue("BA001");
    assertThat(field("必要な本数 (必須)")).hasValue("150");
    assertThat(page.getByLabel("入荷予定日 (必須)")).hasValue("2026-04-10");
  }

  @Test
  @DisplayName("未入荷を今日の作業に出す。一覧は幅 768 と 1,280 で 6 列のまま、横にはみ出さない")
  void showsOverdueAndFitsWidths() {
    items();
    order(1, TODAY.plusDays(3));
    clock.set("2026-04-06T00:15:00Z");
    logIn();
    page.navigate("/today");
    assertThat(page.locator("main")).containsText("未入荷");
    assertAccessible("今日の作業");

    for (var width : new int[] {1280, 768}) {
      page.setViewportSize(width, 800);
      page.navigate("/purchases");
      assertThat(page.locator("thead th")).hasCount(6);
      assertThat(at("order-P000001").locator("[data-testid=state]")).containsText("未入荷");
      assertNoHorizontalOverflow();
      assertAccessible("発注の一覧 " + width);
      page.navigate("/receipts");
      assertNoHorizontalOverflow();
      assertAccessible("入荷の一覧 " + width);
    }
  }

  @Test
  @DisplayName("入れ方を間違えたときは、入力を残して理由を示す")
  void keepsInputOnError() {
    items();
    logIn();
    page.navigate("/purchases");
    page.getByLabel("単品 (必須)").selectOption("BA001");
    field("必要な本数 (必須)").fill("0");
    page.getByLabel("入荷予定日 (必須)").fill("2026-04-10");
    at("record").click();
    assertThat(page.locator(".field-error").first()).isVisible();
    assertThat(page.getByLabel("入荷予定日 (必須)")).hasValue("2026-04-10");
    assertAccessible("入力の誤り");
  }
}
