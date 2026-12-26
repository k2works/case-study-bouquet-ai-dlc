package bouquet.staffweb;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import bouquet.accounts.CustomerAccounts;
import bouquet.catalog.Catalog;
import bouquet.catalog.ProductInput;
import bouquet.ordering.OrderRequest;
import bouquet.ordering.Ordering;
import bouquet.shared.Secret;
import com.deque.html.axecore.playwright.AxeBuilder;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedClass;
import org.junit.jupiter.params.provider.EnumSource;

@Tag("u7")
@DisplayName("結束と出荷の画面の見え方と使いやすさ（S7、NFR11、NFR12）")
@ParameterizedClass(name = "{0}")
@EnumSource(ScreenTest.Engine.class)
class BundlingScreenTest extends ScreenTest {
  private String shipDay;

  private void prepare(int stock, int orderCount) {
    var supplier = addSupplier("花の市場");
    addItem("BA001", "バラ 赤", supplier, 3);
    database
        .asOwner()
        .sql(
            "INSERT INTO stock_lot (lot_id, item_code, arrival_date, expiry_date, received_quantity,"
                + " remaining_quantity, origin, purchase_number) VALUES ('L1', 'BA001',"
                + " '2026-04-01', '2026-05-30', :n, :n, 'initial', NULL)")
        .param("n", Math.max(stock, 100))
        .update();
    app.get(Catalog.class)
        .registerProduct(
            SATO,
            "HT001",
            new ProductInput("春のブーケ", "説明", 3300, List.of(new ProductInput.Line("BA001", 4))))
        .value();
    app.get(CustomerAccounts.class)
        .register("結束 太郎", "taro@example.com", new Secret("とても長いパスワード 12345"))
        .value();
    var customerId =
        database.asOwner().sql("SELECT customer_id FROM customer").query(String.class).single();
    for (var i = 1; i <= orderCount; i++) {
      app.get(Ordering.class)
          .confirmOrder(
              bouquet.shared.Actor.customer(customerId),
              new OrderRequest(
                  "key-" + i,
                  "HT001",
                  LocalDate.parse("2026-04-10"),
                  "届け先 花子",
                  "東京都千代田区 1-1",
                  "0312345678",
                  "贈り主 太郎",
                  "おめでとう"))
          .value();
    }
    shipDay =
        database
            .asOwner()
            .sql("SELECT min(ship_date)::text FROM shop_order")
            .query(String.class)
            .single();
    clock.set(shipDay + "T00:15:00Z");
    if (stock == 0) {
      database.asOwner().sql("UPDATE stock_lot SET remaining_quantity = 0").update();
    }
  }

  private void assertAccessible(String state) {
    var violations =
        new AxeBuilder(page)
            .withTags(List.of("wcag2a", "wcag2aa", "wcag21a", "wcag21aa", "best-practice"))
            .analyze()
            .getViolations();
    assertThat(violations)
        .as(state)
        .extracting(rule -> rule.getId() + ": " + rule.getNodes().getFirst().getHtml())
        .isEmpty();
  }

  @Test
  @DisplayName("指示、確かめ、結束、出荷の流れを画面で通す。どの状態も WCAG 2.1 AA の違反がなく、横にはみ出さない")
  void bundlesAndShipsOnScreen() {
    prepare(100, 2);
    logIn();
    page.navigate("/bundling");
    assertThat(at("products")).containsText("春のブーケ");
    assertThat(at("lot-uses")).isVisible();
    assertAccessible("S7 結束指示");

    at("bundle").click();
    assertThat(at("bundle-confirm")).containsText("2 件");
    assertAccessible("S7 結束の確かめ");
    at("confirm").click();
    assertThat(at("notice")).containsText("2 件を結束済みにしました。");

    page.navigate("/bundling/shipping");
    assertThat(at("bundled-orders")).containsText("O000001");
    assertThat(at("bundled-orders")).containsText("届け先 花子");
    assertAccessible("S7 出荷");
    at("ship").click();
    assertThat(at("notice")).containsText("2 件を出荷済みにしました。");
    assertThat(at("empty")).isVisible();
    assertAccessible("S7 出荷後");

    for (var width : List.of(1280, 1024, 768, 360, 320)) {
      page.setViewportSize(width, 800);
      page.navigate("/bundling");
      assertNoHorizontalOverflow();
      page.navigate("/bundling/shipping");
      assertNoHorizontalOverflow();
    }
  }

  @Test
  @DisplayName("今日の作業に、今日まだ終わっていない件数が出て、結束と出荷へ進める。出荷日を過ぎて記録のない受注が対応が必要に出る")
  void showsOnTodayWork() {
    prepare(100, 2);
    logIn();
    page.navigate("/today");
    assertThat(page.locator("main")).containsText("結束と出荷");
    page.locator("main a[href='/bundling']").first().click();
    assertThat(at("products")).containsText("春のブーケ");

    database
        .asOwner()
        .sql("UPDATE shop_order SET ship_date = ship_date - 3, delivery_date = delivery_date - 3")
        .update();
    // S2 の読み取りは 2 秒の間、結果を共有する（SingleFlight）。
    page.waitForTimeout(2500);
    page.navigate("/today");
    assertThat(page.locator("main")).containsText("の出荷が記録されていません");
    assertAccessible("今日の作業（結束と出荷の知らせ）");
  }

  @Test
  @DisplayName("キーボードだけで、結束と出荷できずを通せる。確かめの画面は Esc で閉じず、Tab で確定のボタンへ進める")
  void worksWithKeyboardOnly() {
    prepare(100, 2);
    logIn();
    page.navigate("/bundling");
    moveTo("bundle");
    press("Enter");
    assertThat(at("bundle-confirm")).containsText("2 件");
    press("Escape");
    assertThat(at("bundle-confirm")).isVisible();
    moveTo("confirm");
    press("Enter");
    assertThat(at("notice")).containsText("2 件を結束済みにしました。");

    page.navigate("/bundling/shipping");
    moveTo("ship");
    press("Enter");
    assertThat(at("notice")).containsText("2 件を出荷済みにしました。");
  }

  @Test
  @DisplayName("確かめの画面は、Tab で「やめる」へ、もう 1 回で確定のボタンへ進み、Esc では閉じない（結束の確かめと出荷できずの確かめ）")
  void confirmationScreensKeepTheDocumentedFocusOrder() {
    prepare(100, 2);
    logIn();
    page.navigate("/bundling");
    moveTo("bundle");
    press("Enter");
    assertThat(at("bundle-confirm")).isVisible();
    moveTo("cancel");
    press(tabKey());
    assertThat(focusedTestId()).isEqualTo("confirm");
    press("Escape");
    assertThat(at("bundle-confirm")).isVisible();

    page.navigate("/bundling/could-not-ship/O000001");
    assertThat(page.locator("main")).containsText("出荷できずにする");
    // 最初のフォーカスは「やめる」のリンク（戻る）。確定のボタンは Tab で 1 つ進んだところ。
    moveTo("cancel");
    press(tabKey());
    assertThat(focusedTestId()).isEqualTo("confirm");
    press("Escape");
    assertThat(page.url()).contains("/bundling/could-not-ship/O000001");
    assertThat(at("confirm")).isVisible();
    // 戻るリンクで指示の画面へ戻る。
    moveTo("cancel");
    press("Enter");
    page.waitForURL("**/bundling");
  }

  @Test
  @DisplayName("材料が足りない受注は別に示し、出荷できずの確かめを通すと、月ごとの件数に出る")
  void showsShortageAndCouldNotShip() {
    prepare(0, 1);
    logIn();
    page.navigate("/bundling");
    assertThat(at("insufficient")).containsText("足りません");
    assertAccessible("S7 材料が足りない");

    page.navigate("/bundling/could-not-ship/O000001");
    assertThat(page.locator("main")).containsText("出荷できずにする");
    assertAccessible("S7 出荷できずの確かめ");
    at("confirm").click();
    assertThat(at("notice")).containsText("出荷できずにしました");

    page.navigate("/bundling/could-not-ship-counts");
    assertThat(at("counts")).containsText("1 件");
    assertAccessible("S7 月ごとの件数");
    page.locator("[data-testid=counts] a").first().click();
    assertThat(at("orders")).containsText("O000001");
    assertAccessible("S7 月の一覧");
  }
}
