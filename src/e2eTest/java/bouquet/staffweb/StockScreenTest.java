package bouquet.staffweb;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import bouquet.stockplanning.Correction;
import bouquet.stockplanning.Correction.Reason;
import bouquet.stockplanning.Disposal;
import bouquet.stockplanning.ItemQuantity;
import bouquet.stockplanning.NewLot;
import bouquet.stockplanning.StockLot;
import bouquet.stockplanning.StockLot.Origin;
import bouquet.stockplanning.StockPlanning;
import com.deque.html.axecore.playwright.AxeBuilder;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedClass;
import org.junit.jupiter.params.provider.EnumSource;

@Tag("u3")
@DisplayName("在庫予定、廃棄、修正、集計、今日の作業の画面（US3.1 から US3.4、US8.1、US8.2、US4.6、NFR11.6、NFR11.7、NFR12.4）")
@ParameterizedClass(name = "{0}")
@EnumSource(ScreenTest.Engine.class)
class StockScreenTest extends ScreenTest {
  private static final AtomicBoolean BROKEN_KIND_FAILS = new AtomicBoolean();
  private static boolean isBrokenKindRegistered;

  private static StockPlanning planning() {
    return app.get(StockPlanning.class);
  }

  private static void items() {
    var supplier = addSupplier("花の市場");
    addItem("BA001", "バラ 赤", supplier, 3);
    addItem("BA002", "バラ 白", supplier, 3);
  }

  private static StockLot lot(String item, String arrival, int quantity) {
    return planning()
        .receiveLot(
            SATO,
            new NewLot(
                item,
                LocalDate.parse(arrival),
                quantity,
                Origin.PURCHASE,
                "P-" + item + arrival + quantity))
        .value();
  }

  private static void use(String order, String date, String item, int quantity) {
    planning()
        .putPlannedUses(order, LocalDate.parse(date), List.of(new ItemQuantity(item, quantity)))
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

  // ---- 今日の作業（S2） ----

  @Test
  @DisplayName("今日の作業は、間に合わない不足、間に合う不足、期限の順に、文字と記号で示す（BR18.1）")
  void showsTodayWork() {
    items();
    lot("BA001", "2026-04-01", 10);
    lot("BA001", "2026-03-25", 20);
    use("J-1", "2026-04-05", "BA001", 15);
    use("J-2", "2026-04-02", "BA002", 5);
    logIn();

    page.navigate("/today");

    assertThat(page.locator("nav.menu a[aria-current=page]")).hasText("今日の作業");
    assertThat(at("kind-10")).containsText("間に合わない不足");
    assertThat(at("kind-10")).containsText("BA002");
    assertThat(at("kind-10")).containsText("! 急ぎ");
    assertThat(at("kind-10")).containsText("影響を受ける受注: J-2");
    assertThat(at("kind-20")).containsText("BA001");
    assertThat(at("kind-20")).containsText("△ 確認");
    assertThat(at("kind-40")).containsText("期限を過ぎています");
    var kinds = page.locator("section[data-testid^=kind-] h2");
    assertThat(kinds.nth(0)).containsText("間に合わない不足");
    assertThat(kinds.nth(1)).containsText("間に合う不足");
    // U4 の「未入荷」（order 30）が、期限（order 40）の前に入る。
    assertThat(kinds.nth(2)).containsText("未入荷");
    assertThat(kinds.nth(3)).containsText("期限");
    assertAccessible("今日の作業");
  }

  @Test
  @DisplayName("1 つの種類が読み込めなくても、ほかは出し、読み直すと直る（BR18.4）")
  void isolatesFailedKind() {
    items();
    if (!isBrokenKindRegistered) {
      isBrokenKindRegistered = true;
      app.get(TodayWork.class)
          .registerNoticeSource(
              "試しの種類",
              95,
              () -> {
                if (BROKEN_KIND_FAILS.get()) {
                  throw new IllegalStateException("試しの失敗");
                }
                return new TodayWork.NoticeBatch(0, List.of());
              });
    }
    BROKEN_KIND_FAILS.set(true);
    logIn();

    page.navigate("/today");

    assertThat(at("kind-95").getByTestId("failed")).containsText("読み込めませんでした");
    assertThat(at("kind-10")).containsText("いまはありません");
    BROKEN_KIND_FAILS.set(false);
    at("kind-95").getByText("読み直す").click();
    assertThat(at("kind-95").getByTestId("failed")).hasCount(0);
    assertThat(at("kind-95")).containsText("いまはありません");
  }

  // ---- 在庫予定（S3、S3-1） ----

  @Test
  @DisplayName("全単品の見込みを示し、不足と廃棄は文字と記号で目立たせ、日数を選べる（BR19.1、BR19.2）")
  void showsForecastList() {
    items();
    lot("BA001", "2026-04-01", 30);
    use("J-1", "2026-04-03", "BA001", 10);
    use("J-2", "2026-04-02", "BA002", 5);
    logIn();

    page.navigate("/forecast");

    assertThat(at("item-BA001")).containsText("廃棄 20本");
    assertThat(at("item-BA002")).containsText("! 不足 1日 5本");
    assertThat(page.locator("thead th")).hasCount(3 + 14);
    at("days-30").click();
    assertThat(page.locator("thead th")).hasCount(3 + 30);
    page.navigate("/forecast?days=91");
    assertThat(at("error-summary")).containsText("日数は 1 から 90 の間で選んでください。");
    assertAccessible("在庫予定の一覧");
  }

  @Test
  @DisplayName("単品が 1 つもなければ、案内と基本情報への入口を示す（BR19.3）")
  void guidesWhenNoItems() {
    logIn();

    page.navigate("/forecast");

    assertThat(at("empty")).containsText("単品がまだ登録されていません");
    assertThat(at("empty").getByRole(com.microsoft.playwright.options.AriaRole.LINK))
        .hasAttribute("href", "/basic-info/items");
  }

  @Test
  @DisplayName("単品の日別の表に、発注の最終日と間に合うか、影響を受ける受注を示し、廃棄と修正へ進める（BR17.1、BR17.2、BR19.4）")
  void showsDeadlineOnItemForecast() {
    items();
    lot("BA001", "2026-04-01", 10);
    use("J-1", "2026-04-02", "BA001", 40);
    logIn();

    page.navigate("/items/BA001/forecast");

    assertThat(at("shortages")).containsText("! 不足 4/2 に 30本");
    assertThat(at("shortages")).containsText("間に合いません");
    assertThat(at("shortages")).containsText("影響を受ける受注: J-1");
    at("to-lots").click();
    assertThat(page).hasURL(Pattern.compile("/items/BA001/lots"));
  }

  // ---- 廃棄（S3-2） ----

  @Test
  @DisplayName("期限が今日のものと過ぎたものを見分けられ、小窓で確かめてから廃棄でき、キーボードだけで閉じられる（BR14.2、NFR11.7）")
  void disposesWithDialog() {
    items();
    lot("BA001", "2026-03-25", 20);
    lot("BA001", "2026-03-29", 10);
    logIn();
    page.navigate("/disposals");

    assertThat(page.locator("tbody tr").first()).containsText("! 期限切れ 4日");
    assertThat(page.locator("tbody tr").nth(1)).containsText("△ 今日が期限");
    var row = page.locator("tbody tr").first();
    row.getByTestId("quantity").fill("5");
    row.getByTestId("dispose").click();
    var dialog = page.locator("dialog[open]");
    assertThat(dialog).isVisible();
    assertThat(dialog).hasAccessibleName("BA001 の 5本を廃棄しますか");
    assertThat(dialog).hasAccessibleDescription(Pattern.compile("廃棄の後の残り: 15本"));
    assertThat(at("cancel")).isFocused();

    press("Escape");
    assertThat(dialog).hasCount(0);
    assertThat(page.locator("tbody tr").first().getByTestId("dispose")).isFocused();

    page.locator("tbody tr").first().getByTestId("dispose").click();
    assertAccessible("廃棄の小窓");
    at("confirm").click();

    assertThat(at("notice")).containsText("BA001 の 5本を廃棄しました。残り 15本。");
    assertThat(page.locator("tbody tr").first()).containsText("15本");
    assertThat(at("undo-by-correction")).isVisible();
  }

  @Test
  @DisplayName("JavaScript が動かなくても、確かめの画面で廃棄できる")
  void disposesWithoutJavaScript() {
    items();
    lot("BA001", "2026-03-25", 20);
    useContext(contextOptions().setJavaScriptEnabled(false));
    logIn();
    page.navigate("/disposals");

    var row = page.locator("tbody tr").first();
    row.getByTestId("quantity").fill("3");
    row.getByTestId("dispose").click();

    assertThat(page).hasURL(Pattern.compile("/lots/.+/dispose\\?quantity=3"));
    assertThat(page.locator("#confirmation-heading")).containsText("BA001 の 3本を廃棄しますか");
    at("confirm").click();
    assertThat(at("notice")).containsText("BA001 の 3本を廃棄しました。残り 17本。");
  }

  @Test
  @DisplayName("残りより多い本数は、確かめの小窓で断り、残りを示す")
  void refusesTooMany() {
    items();
    lot("BA001", "2026-03-25", 20);
    logIn();
    page.navigate("/disposals");

    var row = page.locator("tbody tr").first();
    row.getByTestId("quantity").fill("21");
    row.getByTestId("dispose").click();

    assertThat(page.locator("dialog[open]").getByTestId("refusal")).containsText("残りは 20 本です。");
    assertThat(page.locator("dialog[open]").getByTestId("confirm")).hasCount(0);
  }

  // ---- 在庫数の修正（S3-3） ----

  @Test
  @DisplayName("理由を選んで直すと、不足が生じたことを一覧に示す（BR15.1、BR15.3）")
  void correctsAndShowsShortage() {
    items();
    lot("BA001", "2026-04-01", 30);
    use("J-1", "2026-04-03", "BA001", 20);
    logIn();
    page.navigate("/items/BA001/lots");
    assertThat(at("shortages")).hasCount(0);

    page.getByTestId("correct").click();
    at("quantity").fill("5");
    save();
    assertThat(at("error-summary")).containsText("理由を選んでください。");
    at("reason-miscounted").check();
    save();

    assertThat(at("notice")).containsText("残りを、5本に直しました。");
    assertThat(at("shortages")).containsText("! 不足 4/3 に 15本");
    assertAccessible("入荷分の一覧");
  }

  @Test
  @DisplayName("先に誰かが変えていたら、何も変えず、今の本数を示す（BR15.6）")
  void showsConflict() {
    items();
    var lot = lot("BA001", "2026-04-01", 30);
    logIn();
    page.navigate("/lots/" + lot.lotId() + "/correction");
    planning()
        .correctLot(SATO, new Correction(lot.lotId(), 25, Reason.MISCOUNTED, 1, null))
        .value();

    at("quantity").fill("10");
    at("reason-damaged").check();
    save();

    assertThat(at("conflict")).containsText("先に変わっています。最新の本数を確かめてください。");
    assertThat(at("conflict-quantity")).containsText("25本");
    assertThat(planning().findLot(lot.lotId()).orElseThrow().remainingQuantity()).isEqualTo(25);
  }

  // ---- 廃棄率（S3-4） ----

  @Test
  @DisplayName("期間の廃棄率を、小数 1 桁で示し、入荷がなければ「計算できません」と示す（BR16）")
  void showsDisposalRates() {
    items();
    var lot = lot("BA001", "2026-03-30", 200);
    planning().disposeLot(SATO, new Disposal(lot.lotId(), 15, 1, null)).value();
    logIn();

    page.navigate("/disposal-rates?from=2026-03-25&to=2026-04-01");
    assertThat(at("total-rate")).hasText("全体の廃棄率: 7.5%");
    assertThat(at("rate-BA001")).containsText(Pattern.compile("200本[\\s\\S]*15本[\\s\\S]*7\\.5%"));

    page.navigate("/disposal-rates?from=2026-01-01&to=2026-01-02");
    assertThat(at("total-rate")).hasText("全体の廃棄率: 計算できません");

    page.navigate("/disposal-rates?from=2026-04-01&to=2026-03-25");
    assertThat(at("error-summary")).containsText("期間の始めは、終わりより前の日にしてください。");
    assertAccessible("廃棄率の集計");
  }

  // ---- 使い始めの在庫（S8） ----

  @Test
  @DisplayName("手元の在庫の切り替えから、使い始めの在庫を登録できる（US1.5）")
  void registersInitialStock() {
    items();
    logIn();
    page.navigate("/basic-info/products");

    at("tab-stock").click();
    at("save").click();
    assertThat(at("error-summary")).isVisible();
    page.selectOption("#itemCode", "BA001");
    at("arrivalDate").fill("2026-03-31");
    at("quantity").fill("40");
    save();

    assertThat(at("notice")).containsText("BA001 の 40本を登録しました。");
    assertAccessible("手元の在庫");
    page.navigate("/items/BA001/forecast");
    assertThat(at("day-2026-04-01")).containsText("40");
  }

  // ---- 幅 ----

  @Test
  @DisplayName("幅 768 と 1,280 で、画面が横にはみ出さない（NFR12.4）")
  void fitsWidths() {
    items();
    var lot = lot("BA001", "2026-03-25", 20);
    use("J-1", "2026-04-02", "BA002", 5);
    logIn();
    var screens =
        List.of(
            "/today",
            "/forecast?days=90",
            "/items/BA001/forecast",
            "/disposals",
            "/items/BA001/lots",
            "/lots/" + lot.lotId() + "/correction",
            "/disposal-rates",
            "/basic-info/stock");
    for (var width : List.of(1280, 768)) {
      page.setViewportSize(width, 800);
      for (var path : screens) {
        page.navigate(path);
        assertNoHorizontalOverflow();
      }
    }
  }
}
