package bouquet.staffweb;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import bouquet.accounts.CustomerAccounts;
import bouquet.catalog.Catalog;
import bouquet.catalog.ProductInput;
import bouquet.ordering.OrderRequest;
import bouquet.ordering.Ordering;
import bouquet.privacy.StalledRequests;
import bouquet.shared.Actor;
import bouquet.shared.Secret;
import com.deque.html.axecore.playwright.AxeBuilder;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedClass;
import org.junit.jupiter.params.provider.EnumSource;

@Tag("u8")
@DisplayName("個人情報を消す画面、消去済みの表示、休止中の画面の見え方と使いやすさ（S9、C4、S6、NFR11.17、NFR11.18、NFR12.9）")
@ParameterizedClass(name = "{0}")
@EnumSource(ScreenTest.Engine.class)
class ErasureScreenTest extends ScreenTest {
  private static final String PASSWORD_TEXT = "とても長いパスワード 12345";
  private static final String RECIPIENT = "届け先 花子";
  private static final String ERASED = "個人情報は消去済みです";

  private void prepareProduct() {
    var supplier = addSupplier("花の市場");
    addItem("BA001", "バラ 赤", supplier, 3);
    database
        .asOwner()
        .sql(
            "INSERT INTO stock_lot (lot_id, item_code, arrival_date, expiry_date, received_quantity,"
                + " remaining_quantity, origin, purchase_number) VALUES ('L1', 'BA001',"
                + " '2026-04-01', '2026-05-30', 500, 500, 'initial', NULL)")
        .update();
    app.get(Catalog.class)
        .registerProduct(
            SATO,
            "HT001",
            new ProductInput("春のブーケ", "説明", 3300, List.of(new ProductInput.Line("BA001", 4))))
        .value();
  }

  private String customer(String name, String email) {
    app.get(CustomerAccounts.class).register(name, email, new Secret(PASSWORD_TEXT)).value();
    return database
        .asOwner()
        .sql("SELECT customer_id FROM customer WHERE email = :e")
        .param("e", email)
        .query(String.class)
        .single();
  }

  private String order(String customerId, String key) {
    return app.get(Ordering.class)
        .confirmOrder(
            Actor.customer(customerId),
            new OrderRequest(
                key,
                "HT001",
                LocalDate.parse("2026-04-10"),
                RECIPIENT,
                "東京都千代田区 1-1",
                "0312345678",
                "贈り主 太郎",
                "おめでとう"))
        .value()
        .order()
        .orderNumber();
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

  private void assertFitsWidths(String path) {
    for (var width : List.of(1280, 768, 360)) {
      page.setViewportSize(width, 800);
      page.navigate(path);
      assertNoHorizontalOverflow();
    }
    page.setViewportSize(1280, 800);
  }

  private void search(String word) {
    page.navigate("/customers");
    at("query").fill(word);
    at("search").click();
  }

  @Test
  @DisplayName("探して開き、小窓で消えるものと残るものを読む。やめるに位置があり、Esc で閉じ、開いたリンクへ戻る。消すと結果が状態で出る")
  void erasesWithDialog() {
    prepareProduct();
    customer("消去 太郎", "erase@example.com");
    logIn();
    search("消去");
    assertAccessible("S9 検索の結果");

    at("erase").click();
    var dialog = page.locator("dialog[open]");
    assertThat(dialog).isVisible();
    assertThat(at("cancel")).isFocused();
    assertThat(dialog).containsText("消えるもの");
    assertThat(dialog).containsText("残るもの");
    assertThat(dialog).containsText("元に戻せません");
    assertAccessible("S9 消去の小窓");

    press("Escape");
    assertThat(dialog).isHidden();
    assertThat(at("erase")).isFocused();

    at("erase").click();
    assertThat(page.locator("dialog[open]")).isVisible();
    at("confirm").click();
    page.waitForURL("**/customers?erasure=completed");
    assertThat(at("erasure-status")).containsText("個人情報を消しました。");
    assertAccessible("S9 消した後");
    assertThat(page.locator("body")).not().containsText("消去 太郎");

    search("消去");
    assertThat(at("no-result")).isVisible();
  }

  @Test
  @DisplayName("キーボードだけで、探す、開く、やめるに位置がある、消すまで進める")
  void erasesWithKeyboardOnly() {
    prepareProduct();
    customer("鍵盤 太郎", "keys@example.com");
    logIn();
    page.navigate("/customers");
    moveTo("query");
    type("鍵盤");
    press("Enter");
    assertThat(at("erase")).isVisible();
    moveTo("erase");
    press("Enter");
    assertThat(at("cancel")).isFocused();
    moveTo("confirm");
    press("Enter");
    page.waitForURL("**/customers?erasure=completed");
    assertThat(at("erasure-status")).isVisible();
  }

  @Test
  @DisplayName("出荷前の受注があれば、実行を出さず、注文番号と状態と S6 へのリンクの一覧を示す")
  void listsUnshippedOrders() {
    prepareProduct();
    var id = customer("出荷前 太郎", "busy@example.com");
    var number = order(id, "busy-1");
    logIn();
    search("出荷前");
    at("erase").click();
    var dialog = page.locator("dialog[open]");
    assertThat(dialog).isVisible();
    assertThat(at("refusal")).containsText("出荷前の受注があるため");
    assertThat(at("unshipped-orders")).containsText(number);
    assertThat(at("unshipped-orders")).containsText("受付済み");
    assertThat(at("confirm")).hasCount(0);
    assertThat(at("cancel")).isFocused();
    assertAccessible("S9 出荷前の受注がある小窓");
    press("Escape");

    page.navigate("/customers/" + id + "/erasure");
    assertThat(at("unshipped-orders").locator("a").first())
        .hasAttribute("href", "/orders/" + number);
    assertAccessible("S9 出荷前の受注がある画面");
  }

  @Test
  @DisplayName("止まっている求めの枠は、得意先の番号と求めた日だけで、「もう一度行う」で最後まで行う")
  void resumesStalledRequest() {
    prepareProduct();
    var id = customer("止まる 太郎", "stalled@example.com");
    StalledRequests.stallChecking(
        Path.of("build/test-ledger"), id, Instant.parse("2026-03-30T00:00:00Z"));
    logIn();
    page.navigate("/customers");
    assertThat(at("stalled-requests")).containsText("途中で止まっている消去");
    assertThat(at("stalled-requests")).containsText("得意先は、終わるまでログインできません。");
    assertThat(at("stalled-" + id)).containsText(id);
    assertThat(page.locator("body")).not().containsText("止まる 太郎");
    assertAccessible("S9 止まっている求めの枠");
    assertFitsWidths("/customers");

    at("stalled-" + id).getByTestId("resume").click();
    page.waitForURL("**/customers?erasure=resumed");
    assertThat(at("erasure-status")).containsText("最後まで行いました");
    assertThat(at("stalled-" + id)).hasCount(0);
  }

  @Test
  @DisplayName("消去済みの受注は、S6 と C4 に、文字の「個人情報は消去済みです」で出る。幅 1,280、768、360 で横にはみ出さない")
  void showsErasedOrders() {
    prepareProduct();
    var id = customer("表示 花子", "shown@example.com");
    var number = order(id, "shown-1");
    database
        .asOwner()
        .sql(
            "UPDATE shop_order SET anonymized_at = now(), recipient_name = NULL,"
                + " recipient_address = NULL, recipient_phone = NULL, sender_name = NULL,"
                + " message = NULL WHERE order_number = :n")
        .param("n", number)
        .update();
    logIn();
    page.navigate("/orders/" + number);
    assertThat(at("erased")).containsText(ERASED);
    assertThat(page.locator("body")).not().containsText(RECIPIENT);
    assertAccessible("S6 消去済みの受注");
    assertFitsWidths("/orders/" + number);
    page.navigate("/orders");
    assertAccessible("S6 受注の一覧");

    page.navigate("/shop/login");
    page.getByLabel("メールアドレス").fill("shown@example.com");
    page.getByLabel("パスワード").fill(PASSWORD_TEXT);
    page.getByRole(
            com.microsoft.playwright.options.AriaRole.BUTTON,
            new com.microsoft.playwright.Page.GetByRoleOptions().setName("ログイン"))
        .click();
    page.navigate("/shop/orders/" + number);
    assertThat(at("erased")).containsText(ERASED);
    assertThat(page.locator("body")).not().containsText(RECIPIENT);
    assertAccessible("C4 消去済みの受注");
    assertFitsWidths("/shop/orders/" + number);
  }

  @Test
  @DisplayName("休止中は、社内向けと得意先向けの文言で 503 を返し、理由を出さない。見出し、lang、role=status があり、横にはみ出さない")
  void showsSuspendedPages() {
    prepareProduct();
    logIn();
    var flag = app.get(bouquet.shared.ServiceFlag.class);
    flag.suspend(bouquet.shared.ServiceFlag.REDOING);
    try {
      var staff = page.navigate("/customers");
      assertThat(staff.status()).isEqualTo(503);
      assertThat(page.locator("html")).hasAttribute("lang", "ja");
      assertThat(page.locator("h1")).hasText("休止中");
      assertThat(page.locator("[role=status]")).hasText("ただいま休止しています。管理者に連絡してください。");
      assertThat(page.locator("body")).not().containsText("restore");
      assertThat(page.locator("body")).not().containsText("戻す");
      assertAccessible("休止中（社内）");
      assertFitsWidths("/customers");

      var shop = page.navigate("/shop/products");
      assertThat(shop.status()).isEqualTo(503);
      assertThat(page.locator("html")).hasAttribute("lang", "ja");
      assertThat(page.locator("h1")).hasText("休止中");
      assertThat(page.locator("[role=status]")).hasText("ただいま休止しています。しばらくしてから、もう一度お試しください。");
      assertThat(page.locator("body")).not().containsText("restore");
      assertAccessible("休止中（得意先）");
      assertFitsWidths("/shop/products");
    } finally {
      flag.clear();
    }
  }
}
