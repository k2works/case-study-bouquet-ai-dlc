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

@Tag("u6")
@DisplayName("受注の画面の届け日の変更と取り消しの見え方と使いやすさ（S6、NFR11、NFR12）")
@ParameterizedClass(name = "{0}")
@EnumSource(ScreenTest.Engine.class)
class OrderChangeScreenTest extends ScreenTest {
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
        .register("変更 太郎", "taro@example.com", new Secret("とても長いパスワード 12345"))
        .value();
    var customerId =
        database.asOwner().sql("SELECT customer_id FROM customer").query(String.class).single();
    app.get(Ordering.class)
        .confirmOrder(
            bouquet.shared.Actor.customer(customerId),
            new OrderRequest(
                "key-1",
                "HT001",
                LocalDate.parse("2026-04-10"),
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
  @DisplayName("確かめ、変更、履歴、取り消しの流れを画面で通す。どの状態も WCAG 2.1 AA の違反がなく、横にはみ出さない")
  void changesAndCancelsOnScreen() {
    prepare();
    logIn();
    page.navigate("/orders/O000001");
    assertAccessible("S6 詳細（変更の入口）");

    page.locator("#newDate").fill("2026-04-14");
    at("check").click();
    assertThat(at("check-text")).containsText("に変更できます。");
    assertAccessible("S6 確かめ（変更できる）");
    at("change-confirm").click();
    assertThat(at("notice")).containsText("O000001 の届け日を 4月14日に変更しました。");
    assertThat(at("delivery-date")).containsText("4月14日");
    assertThat(at("history-table")).containsText("sato");
    assertAccessible("S6 変更後（履歴）");

    page.locator("#newDate").fill("2026-04-02");
    at("check").click();
    assertThat(at("check-message").or(at("check-text"))).containsText("お届け日は");
    assertAccessible("S6 範囲の外");

    at("cancel-order").click();
    assertThat(at("confirmation")).containsText("O000001");
    assertThat(at("confirmation")).containsText("変更 太郎");
    assertAccessible("S6 取り消しの確かめ");
    at("confirm").click();
    assertThat(at("notice")).containsText("O000001 を取り消しました。");
    assertThat(at("status")).hasText("取り消し");
    assertAccessible("S6 取り消し後");
    for (var width : List.of(1280, 768, 360, 320)) {
      page.setViewportSize(width, 800);
      page.navigate("/orders/O000001");
      assertNoHorizontalOverflow();
    }
  }

  @Test
  @DisplayName("材料が間に合わない日は、案内と近い日を示し、近い日を選ぶと、その日を確かめ直す")
  void suggestsNearDates() {
    prepare();
    database.asOwner().sql("UPDATE stock_lot SET remaining_quantity = 0").update();
    logIn();
    page.navigate("/orders/O000001");

    page.locator("#newDate").fill("2026-04-03");
    at("check").click();
    assertThat(at("check-text")).containsText("材料が間に合わず");
    assertThat(at("near-dates")).isVisible();
    assertAccessible("S6 確かめ（近い日）");
    at("near-date").first().click();
    assertThat(at("check-text")).containsText("に変更できます。");
    assertThat(at("change-confirm")).isVisible();
  }
}
