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

@Tag("u5")
@DisplayName("社内の受注の検索（S6）と得意先の検索（S9）の見え方と使いやすさ（NFR11.12、NFR12）")
@ParameterizedClass(name = "{0}")
@EnumSource(ScreenTest.Engine.class)
class OrderStaffScreenTest extends ScreenTest {
  private void prepare() {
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
    app.get(CustomerAccounts.class)
        .register("検索 太郎", "taro@example.com", new Secret("とても長いパスワード 12345"))
        .value();
    var customerId =
        database.asOwner().sql("SELECT customer_id FROM customer").query(String.class).single();
    app.get(Ordering.class)
        .confirmOrder(
            bouquet.shared.Actor.customer(customerId),
            new OrderRequest(
                "key-1",
                "HT001",
                LocalDate.parse("2026-04-03"),
                "届け先 花子",
                "東京都千代田区 1-1",
                "0312345678",
                "贈り主 太郎",
                "おめでとう"))
        .value();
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
  @DisplayName("検索の画面と詳細の画面に、WCAG 2.1 AA の違反がない。受注と得意先のメニューがある")
  void hasNoAccessibilityViolations() {
    prepare();
    logIn();
    page.navigate("/orders");
    assertAccessible("S6 検索");
    assertThat(page.locator("nav.menu")).containsText("受注");
    assertThat(page.locator("nav.menu")).containsText("得意先");
    field("注文番号、得意先のお名前、届け先のお名前").fill("O000001");
    at("search").click();
    assertThat(at("orders")).containsText("O000001");
    assertAccessible("S6 結果");
    page.locator("a", new com.microsoft.playwright.Page.LocatorOptions().setHasText("O000001"))
        .first()
        .click();
    assertThat(at("order-number")).hasText("O000001");
    assertAccessible("S6 詳細");
    page.navigate("/orders?deliveryFrom=ちがう");
    assertAccessible("S6 誤り");
    page.navigate("/customers");
    assertAccessible("S9 検索");
    field("お名前の一部").fill("検索");
    at("search").click();
    assertThat(at("customers")).containsText("taro@example.com");
    assertAccessible("S9 結果");
    at("issue").click();
    assertAccessible("S9 確かめ");
  }

  @Test
  @DisplayName("幅 360 でも 1,280 でも、横にはみ出さない")
  void fitsWidths() {
    prepare();
    logIn();
    for (var width : List.of(1280, 768, 360, 320)) {
      page.setViewportSize(width, 800);
      for (var path :
          List.of(
              "/orders",
              "/orders?q=O000001",
              "/orders/O000001",
              "/customers",
              "/customers?q=%E6%A4%9C%E7%B4%A2")) {
        page.navigate(path);
        assertNoHorizontalOverflow();
      }
    }
  }
}
