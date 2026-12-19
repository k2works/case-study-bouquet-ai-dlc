package bouquet.staffweb;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import bouquet.accounts.Accounts;
import bouquet.shared.Actor;
import bouquet.testing.Staff;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedClass;
import org.junit.jupiter.params.provider.EnumSource;

@Tag("u1")
@DisplayName("端から端まで（US1.1 から US1.3、US2.2、US3.2、NFR11.2、NFR12.2）")
@ParameterizedClass(name = "{0}")
@EnumSource(ScreenTest.Engine.class)
class WalkthroughTest extends ScreenTest {
  private static final String NEW_PASSWORD = "あたらしい 花の 合言葉 2026";

  private static String temporaryPassword() {
    return app.get(Accounts.class)
        .reissueAdminPassword(Actor.system("reset-admin-password"), Staff.SATO)
        .value()
        .password()
        .reveal();
  }

  @Test
  @DisplayName("仮のパスワードのログインから、単品の登録、もとの資料と同じ在庫予定の表まで進める")
  void goesFromFirstLoginToForecast() {
    page.navigate("/");
    assertThat(at("message")).hasText("ログインしてください。");
    at("staff-id").fill(Staff.SATO);
    at("password").fill(temporaryPassword());
    at("log-in").click();

    at("new-password").fill(NEW_PASSWORD);
    at("new-password-again").fill(NEW_PASSWORD);
    at("decide-password").click();
    assertThat(at("staff-name")).hasText("ログイン中: 佐藤");

    at("tab-suppliers").click();
    at("add").click();
    field("名称 (必須)").fill("花の市場");
    field("連絡先 (必須)").fill("03-1111-1111");
    save();
    assertThat(at("notice")).containsText("仕入先 花の市場 を登録しました。");

    at("tab-items").click();
    at("add").click();
    field("単品コード (必須)").fill("ｂａ００１");
    field("名称 (必須)").fill("バラ 赤");
    field("仕入先 (必須)").selectOption("花の市場");
    field("品質維持可能日数 (必須)").fill("3");
    field("発注リードタイム (必須)").fill("2");
    field("購入単位数 (必須)").fill("１００");
    save();
    assertThat(at("notice")).containsText("単品 BA001 を登録しました。");

    addCheckData();
    at("forecast-BA001").click();
    assertThat(page.locator("h1")).hasText("BA001 バラ 赤");
    assertThat(at("as-of")).hasText("4月1日 9:15 の内容です");
    assertRow("2026-04-01", "4/1", "300", "50", "0", "130", "300", "0", "0");
    assertRow("2026-04-02", "4/2", "200", "80", "50", "300", "200", "0", "0");
    assertRow("2026-04-03", "4/3", "200", "20", "300", "200", "200", "廃 30", "0");
    assertRow("2026-04-04", "4/4", "0", "400", "100", "200", "0", "0", "0");
    assertRow("2026-04-05", "4/5", "0", "170", "130", "0", "0", "0", "0");
    assertRow("2026-04-06", "4/6", "100", "40", "0", "0", "100", "廃 90", "0");
  }

  private void assertRow(String date, String... cells) {
    assertThat(at("day-" + date).locator("th, td")).hasText(List.of(cells).toArray(String[]::new));
  }

  @Test
  @DisplayName("ログイン、決め直し、3 つの登録、変更、日別の表を、キーボードだけで終えられる（NFR11.2）")
  void worksWithKeyboardOnly() {
    var temporary = temporaryPassword();
    page.navigate("/login");
    // 初めの位置は担当者 ID。
    assertThat(at("staff-id")).isFocused();
    type(Staff.SATO);
    moveTo("password");
    type(temporary);
    press("Enter");

    page.waitForURL("**/password**");
    moveTo("new-password");
    type(NEW_PASSWORD);
    moveTo("new-password-again");
    type(NEW_PASSWORD);
    press("Enter");
    page.waitForURL("**/basic-info/products");

    moveTo("tab-products");
    press("ArrowRight");
    press("ArrowRight");
    press("Enter");
    page.waitForURL("**/basic-info/suppliers**");
    moveTo("add");
    press("Enter");
    page.waitForURL("**/suppliers/new");
    moveTo("name");
    type("FM 花の市場");
    moveTo("contact");
    type("03-1111-1111");
    moveTo("save");
    press("Enter");
    assertThat(at("notice")).containsText("登録しました。");

    moveTo("tab-suppliers");
    press("ArrowLeft");
    press("Enter");
    page.waitForURL("**/basic-info/items**");
    moveTo("add");
    press("Enter");
    page.waitForURL("**/items/new");
    moveTo("itemCode");
    type("BA001");
    moveTo("name");
    type("バラ 赤");
    moveTo("supplierId");
    choose("F");
    moveTo("shelfLifeDays");
    type("3");
    moveTo("leadTimeDays");
    type("2");
    moveTo("purchaseUnit");
    type("100");
    press("Enter");
    assertThat(at("notice")).containsText("単品 BA001 を登録しました。");

    moveTo("tab-items");
    press("ArrowLeft");
    press("Enter");
    page.waitForURL("**/basic-info/products**");
    moveTo("add");
    press("Enter");
    page.waitForURL("**/products/new");
    moveTo("productCode");
    type("HT001");
    moveTo("name");
    type("春のブーケ");
    moveTo("priceIncludingTax");
    type("3300");
    moveTo("recipe-item");
    choose("B");
    moveTo("recipe-quantity");
    type("4");
    moveTo("save");
    press("Enter");
    assertThat(at("notice")).containsText("商品 HT001 を登録しました。");

    moveTo("edit-HT001");
    press("Enter");
    page.waitForURL("**/products/HT001/edit");
    moveTo("priceIncludingTax");
    page.keyboard().press("ControlOrMeta+a");
    type("3500");
    press("Enter");
    assertThat(at("notice")).containsText("商品 HT001 を変更しました。");
    assertThat(at("row-HT001")).containsText("3,500円");

    moveTo("tab-products");
    press("ArrowRight");
    press("Enter");
    page.waitForURL("**/basic-info/items**");
    moveTo("forecast-BA001");
    press("Enter");
    page.waitForURL("**/items/BA001/forecast**");
    moveTo("days-30");
    press("Enter");
    page.waitForURL("**/forecast?days=30");
    assertThat(page.locator("tbody tr")).hasCount(30);
  }

  private void type(String text) {
    page.keyboard().type(text);
  }

  private void press(String key) {
    page.keyboard().press(key);
  }

  /** 選択肢を、初めの文字で選ぶ。macOS の矢印は、画面のないブラウザでは出ない小窓を開くため使わない。 */
  private void choose(String firstLetter) {
    press(firstLetter);
    assertThat(page.locator("select:focus")).not().hasValue("");
  }

  /** Tab だけで、その部品まで進む。 */
  private void moveTo(String testId) {
    // macOS の Safari は、リンクへは Option と Tab で移る。
    var key = engine == Engine.WEBKIT ? "Alt+Tab" : "Tab";
    for (var i = 0; i < 80; i++) {
      press(key);
      if (focusedTestId().equals(testId)) {
        return;
      }
    }
    throw new AssertionError("Tab で進めません: " + testId + "（" + page.url() + "）");
  }

  @Test
  @DisplayName("JavaScript が使えなくても、3 つの登録と変更ができる")
  void worksWithoutJavaScript() {
    useContext(contextOptions().setJavaScriptEnabled(false));
    page.navigate("/login");
    at("staff-id").fill(Staff.SATO);
    at("password").fill(temporaryPassword());
    at("log-in").click();
    at("new-password").fill(Staff.PASSWORD);
    at("new-password-again").fill(Staff.PASSWORD);
    at("decide-password").click();

    at("tab-suppliers").click();
    at("add").click();
    at("name").fill("花の市場");
    at("contact").fill("03-1111-1111");
    save();
    assertThat(at("notice")).containsText("登録しました。");

    for (var code : List.of("BA001", "KA001")) {
      page.navigate("/basic-info/items/new");
      at("itemCode").fill(code);
      at("name").fill("花 " + code);
      at("supplierId").selectOption("花の市場");
      at("shelfLifeDays").fill("3");
      at("leadTimeDays").fill("2");
      at("purchaseUnit").fill("100");
      save();
      assertThat(at("notice")).containsText("単品 " + code + " を登録しました。");
    }

    page.navigate("/basic-info/products/new");
    at("productCode").fill("HT001");
    at("name").fill("春のブーケ");
    at("priceIncludingTax").fill("3300");
    at("recipe-item").selectOption("BA001 花 BA001");
    at("recipe-quantity").fill("4");
    at("add-line").click();
    assertThat(at("recipe-item")).hasCount(2);
    assertThat(at("productCode")).hasValue("HT001");
    at("recipe-item").nth(1).selectOption("KA001 花 KA001");
    at("recipe-quantity").nth(1).fill("2");
    at("add-line").click();
    at("remove-line").nth(2).click();
    assertThat(at("recipe-item")).hasCount(2);
    // Enter を押しても、行を足さずに保存する。
    at("name").press("Enter");
    assertThat(at("notice")).containsText("商品 HT001 を登録しました。");
    assertThat(at("row-HT001")).containsText("花 BA001 4本、花 KA001 2本");

    at("edit-HT001").click();
    at("remove-line").first().click();
    save();
    assertThat(at("notice")).containsText("商品 HT001 を変更しました。");
    assertThat(at("row-HT001")).not().containsText("BA001");
  }
}
