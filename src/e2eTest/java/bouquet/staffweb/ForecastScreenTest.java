package bouquet.staffweb;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import bouquet.catalog.Catalog;
import bouquet.catalog.ItemInput;
import bouquet.stockplanning.ItemQuantity;
import bouquet.stockplanning.NewLot;
import bouquet.stockplanning.StockLot;
import bouquet.stockplanning.StockPlanning;
import java.time.LocalDate;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedClass;
import org.junit.jupiter.params.provider.EnumSource;

@Tag("u1")
@DisplayName("単品の日別の表（S3-1、US3.2、BR5）")
@ParameterizedClass(name = "{0}")
@EnumSource(ScreenTest.Engine.class)
class ForecastScreenTest extends ScreenTest {

  private String supplier;

  private void item(int shelfLifeDays) {
    supplier = addSupplier("花の市場");
    addItem("BA001", "バラ 赤", supplier, shelfLifeDays);
  }

  /** 入荷分を 1 つ入れる。在庫を足す画面は U2 が作るため、業務の部品を直接呼ぶ。 */
  private static void lot(String arrival, int quantity) {
    app.get(StockPlanning.class)
        .receiveLot(
            SATO,
            new NewLot("BA001", LocalDate.parse(arrival), quantity, StockLot.Origin.INITIAL, null))
        .value();
  }

  private static void use(String order, String date, int quantity) {
    app.get(StockPlanning.class)
        .putPlannedUses(order, LocalDate.parse(date), List.of(new ItemQuantity("BA001", quantity)))
        .value();
  }

  private void assertHeadings(String... headings) {
    assertThat(page.locator("thead tr").nth(1).locator("th")).hasText(headings);
  }

  @Test
  @DisplayName("在庫も予定もないときは、そのことと 0 の表を示す")
  void showsEmptyForecast() {
    item(3);
    logIn();
    page.navigate("/items/BA001/forecast");
    assertThat(at("empty")).hasText("在庫と予定がまだありません。");
    assertThat(at("facts")).hasText("品質維持 3日 / 発注リードタイム 2日 / 購入単位 100本");
    assertThat(page.locator("tbody tr")).hasCount(14);
    assertHeadings("2日前", "1日前", "当日の入荷");
    assertThat(at("check-data")).hasCount(0);
  }

  @Test
  @DisplayName("期間を選べ、場所に残り、「最新にする」で保つ。正しくない日数は 14 日で示す（BR5.8）")
  void choosesPeriod() {
    item(3);
    logIn();
    page.navigate("/items/BA001/forecast");
    assertThat(at("days-14")).hasAttribute("aria-current", "true");
    at("days-90").click();
    assertThat(page).hasURL(Pattern.compile("days=90"));
    assertThat(page.locator("tbody tr")).hasCount(90);

    use("J-1", "2026-04-02", 20);
    clock.set("2026-04-01T00:20:00Z");
    at("refresh").click();
    assertThat(at("as-of")).hasText("4月1日 9:20 の内容です");
    assertThat(page).hasURL(Pattern.compile("days=90"));
    assertThat(at("day-2026-04-02").locator("td").last()).hasText("! 不足 20本この不足から発注する");

    page.navigate("/items/BA001/forecast?days=0");
    assertThat(page.locator("tbody tr")).hasCount(14);
    page.navigate("/items/BA001/forecast?days=abc");
    assertThat(page.locator("tbody tr")).hasCount(14);
  }

  @Test
  @DisplayName("期限を過ぎて記録のない本数を、表の上に示す（BR5.6）")
  void showsExpiredUnrecorded() {
    item(3);
    lot("2026-03-25", 20);
    logIn();
    page.navigate("/items/BA001/forecast");
    assertThat(at("expired-unrecorded")).hasText("期限を過ぎた 20本が、廃棄として記録されていません。");
    assertThat(at("empty")).hasCount(0);
  }

  @Test
  @DisplayName("日数を短くした後も、前に入荷した分の列が欠けない")
  void keepsColumnsOfOlderLots() {
    item(5);
    lot("2026-03-30", 40);
    app.get(Catalog.class)
        .changeItem(SATO, "BA001", 1, new ItemInput("バラ 赤", supplier, 1, 2, 100))
        .value();
    logIn();
    page.navigate("/items/BA001/forecast");
    assertHeadings("4日前", "3日前", "2日前", "1日前", "当日の入荷");
    assertThat(at("day-2026-04-03").locator("th, td"))
        .hasText(new String[] {"4/3", "0", "0", "40", "0", "0", "0", "0", "0", "0"});
  }

  @Test
  @DisplayName("品質維持が 0 日なら、残りの列を出さない")
  void hidesRemainingColumns() {
    item(0);
    logIn();
    page.navigate("/items/BA001/forecast");
    assertThat(page.locator("thead tr")).hasCount(1);
    assertThat(page.locator("thead th")).hasText(new String[] {"日付", "入荷", "使用", "廃棄", "不足"});
  }

  @Test
  @DisplayName("7 列を超えたら、古い 3 列とほかの合計にまとめ、「すべて示す」で開く")
  void collapsesManyColumns() {
    item(10);
    lot("2026-03-23", 10);
    lot("2026-03-30", 20);
    lot("2026-04-01", 30);
    logIn();
    page.navigate("/items/BA001/forecast");
    assertHeadings("9日前", "8日前", "7日前", "それより新しい分の合計");
    assertThat(at("day-2026-04-01").locator("th, td"))
        .hasText(new String[] {"4/1", "0", "0", "10", "0", "0", "50", "0", "0"});

    at("show-all").click();
    assertThat(page.locator("thead tr").nth(1).locator("th")).hasCount(10);
    at("days-30").click();
    assertThat(page.locator("thead tr").nth(1).locator("th")).hasCount(10);
  }

  @Test
  @DisplayName("確認用のデータを含むことを示す（BR6）。ない単品は見つからないと示す")
  void marksCheckData() {
    item(3);
    addCheckData();
    logIn();
    page.navigate("/items/BA001/forecast");
    assertThat(at("check-data")).hasText("確認用のデータを含みます。");

    page.navigate("/items/NONE/forecast");
    assertThat(page.locator("h1")).hasText("単品が見つかりません。");
    assertThat(page.getByText("基本情報へ")).isVisible();
  }
}
