package com.bouquet;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.bouquet.projection.ProjectionScenes;
import com.bouquet.shared.Role;
import com.microsoft.playwright.Keyboard;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * 在庫推移（S-07）の棒グラフを、画面から通します（AC4.8.1、AC4.8.2、BR39.1〜BR39.7、NFR2.29〜NFR2.32、NFR3.9、NFR5.50、NFR11.26）。
 *
 * <p>今日は 2026/12/21 です。赤バラは、12/19 に入荷した 30 本（使える最後の日は 12/24）を 12/21 に数え、12/22 に 20 本入荷します。12/24
 * に廃棄が出て、12/25 に不足が出ます。
 */
@Tag("u9")
class StockChartScreenTest extends BrowserTest {

  private static final String MINUS = "\u2212";
  private static final String CHART = "svg.chart";
  private static final List<String> ALLOWED_TAGS = List.of("svg", "g", "rect", "line", "text");
  private static final List<String> ALLOWED_ATTRIBUTES =
      List.of(
          "x",
          "y",
          "x1",
          "y1",
          "x2",
          "y2",
          "width",
          "height",
          "viewBox",
          "text-anchor",
          "class",
          "role",
          "aria-label",
          "aria-hidden",
          "focusable");

  private final ScreenInspection screens = new ScreenInspection();

  private long rose;

  @BeforeEach
  void 赤バラを用意する() {
    rose = shop.item("赤バラ");
    ProjectionScenes.stock(jdbc, rose, "2026-12-21");
    ProjectionScenes.lot(jdbc, rose, "2026-12-19", 30);
    ProjectionScenes.arrival(jdbc, rose, "2026-12-22", 20);
    ProjectionScenes.order(jdbc, rose, "2026-12-21", 10, false);
    ProjectionScenes.order(jdbc, rose, "2026-12-22", 5, false);
    ProjectionScenes.order(jdbc, rose, "2026-12-25", 30, false);
  }

  private Page staff(Role... roles) {
    return open(DESKTOP_WIDTH, testAccounts.loggedInStaff(roles));
  }

  private static Locator values(Page page) {
    return page.locator(CHART + " text.value");
  }

  /** 別の単品を数えた日が今日の状態で入れ、その番号を返します。 */
  private long counted(String name) {
    long item = shop.item(name);
    ProjectionScenes.stock(jdbc, item, "2026-12-21");
    return item;
  }

  @Test
  void 表の在庫予定数_14_個の文字と_棒の数値_14_個の文字が一致する_AC4_8_1() {
    Page page = staff(Role.PURCHASER);
    page.navigate("/staff/projection");

    List<String> table = page.getByTestId("balance").allTextContents();
    List<String> chart = values(page).allTextContents();

    assertThat(table).hasSize(14);
    assertThat(chart).containsExactlyElementsOf(table);
    assertThat(chart.get(4)).isEqualTo(MINUS + "10");
    assertThat(page.getByTestId("chart-section").locator("h3")).hasText("在庫予定数のグラフ");
    assertThat(page.getByTestId("chart-section")).containsText("表の「在庫予定数」と同じ値を、棒で表しています。");
    assertThat(page.locator(CHART + " text.date")).hasCount(14);
    assertThat(page.locator(CHART + " text.date").first()).hasText("12/21");
  }

  @Test
  void マイナスの棒は_0_の線より下に伸び_赤く_数値に_マイナスの記号が付く_AC4_8_2() {
    Page page = staff(Role.PURCHASER);
    page.navigate("/staff/projection");

    Locator minus = page.locator(CHART + " rect.bar.negative");
    Locator plus = page.locator(CHART + " rect.bar:not(.negative)").first();
    double zeroY = Double.parseDouble(page.locator(CHART + " line.zero").getAttribute("y1"));
    long shortDays =
        page.getByTestId("balance").allTextContents().stream()
            .filter(text -> text.startsWith(MINUS))
            .count();

    assertThat(shortDays).isPositive();
    assertThat(minus).hasCount((int) shortDays);
    for (int i = 0; i < shortDays; i++) {
      Locator bar = minus.nth(i);
      assertThat(Double.parseDouble(bar.getAttribute("y"))).isEqualTo(zeroY);
      assertThat(Double.parseDouble(bar.getAttribute("height"))).isPositive();
      assertThat(bar).hasCSS("fill", "rgb(155, 28, 28)");
    }
    assertThat(plus).hasCSS("fill", "rgb(31, 92, 67)");
    double plusBottom =
        Double.parseDouble(plus.getAttribute("y"))
            + Double.parseDouble(plus.getAttribute("height"));
    assertThat(plusBottom).isEqualTo(zeroY);
    assertThat(values(page).nth(4)).hasText(MINUS + "10");
    // 色を消しても、向きと記号で読める。マイナスの数値は棒の下にある
    assertThat(
            Double.parseDouble(values(page).nth(4).getAttribute("y"))
                > Double.parseDouble(minus.first().getAttribute("y"))
                    + Double.parseDouble(minus.first().getAttribute("height")))
        .isTrue();
    // 目盛りの「0」は 1 つだけで、文字の位置が 0 の線の位置に合う（文字の位置は、線より 4 下）
    Locator zeroLabel =
        page.locator(CHART + " text.tick")
            .filter(new Locator.FilterOptions().setHasText(Pattern.compile("^0$")));
    assertThat(zeroLabel).hasCount(1);
    assertThat(Double.parseDouble(zeroLabel.getAttribute("y")) - 4).isEqualTo(zeroY);
    assertThat(page.locator(CHART + " line.zero")).hasCount(1);
    assertThat(page.locator(CHART + " line.zero").getAttribute("y2"))
        .isEqualTo(page.locator(CHART + " line.zero").getAttribute("y1"));
  }

  @Test
  void グラフの要素と属性は_許した一覧の中にあり_style_属性も_style_要素もない_NFR5_50() {
    Page page = staff(Role.PURCHASER);
    page.navigate("/staff/projection");

    @SuppressWarnings("unchecked")
    List<List<String>> found =
        (List<List<String>>)
            page.evaluate(
                """
                () => {
                  const svg = document.querySelector('svg.chart');
                  const all = [svg, ...svg.querySelectorAll('*')];
                  return [
                    [...new Set(all.map(e => e.tagName.toLowerCase()))],
                    [...new Set(all.flatMap(e => [...e.attributes].map(a => a.name)))],
                    [...document.querySelectorAll('[data-testid=chart-section] [style]')].map(e => e.tagName),
                    [...document.querySelectorAll('[data-testid=chart-section] style, [data-testid=chart-section] script')].map(e => e.tagName)
                  ];
                }
                """);

    assertThat(found.get(0)).isNotEmpty().isSubsetOf(ALLOWED_TAGS);
    assertThat(found.get(1)).isNotEmpty().isSubsetOf(ALLOWED_ATTRIBUTES);
    assertThat(found.get(2)).isEmpty();
    assertThat(found.get(3)).isEmpty();
    assertThat(page.content()).doesNotContain("th:utext", "xlink:href");
    // 得意先の情報は、応答に出ない（NFR5.49）
    assertThat(page.content())
        .doesNotContain("例 太郎", "000-0000-0001", "000-0000-0002", "東京都例区例町", "おめでとう");
  }

  @Test
  void ブラウザーの内容の安全の方針に違反が_0_件で_棒が見える_NFR5_50() {
    Page page = staff(Role.PURCHASER);
    List<String> consoleErrors = new ArrayList<>();
    page.onConsoleMessage(message -> {
      if ("error".equals(message.type())) {
        consoleErrors.add(message.text());
      }
    });
    page.addInitScript(
        "window.violations = [];"
            + "document.addEventListener('securitypolicyviolation',"
            + " e => window.violations.push(e.violatedDirective));");
    page.navigate("/staff/projection");

    assertThat(page.locator(CHART + " rect.bar").first()).isVisible();
    assertThat(page.locator(CHART + " rect.bar").first()).hasCSS("fill", "rgb(31, 92, 67)");
    page.waitForLoadState();
    assertThat((List<?>) page.evaluate("window.violations")).isEmpty();
    assertThat(consoleErrors).isEmpty();
  }

  @Test
  void 画像の説明に_最も多い日と不足する日が入り_グラフ自体は操作の対象にならない_NFR2_31() {
    Page page = staff(Role.PURCHASER);
    page.navigate("/staff/projection");

    Locator chart = page.locator(CHART);

    assertThat(chart).hasAttribute("role", "img");
    assertThat(chart)
        .hasAttribute(
            "aria-label",
            Pattern.compile("在庫予定数の推移です。最も多い日は 12/22 の 35 本です。不足する日は 12/25 に 10 本不足、.*"));
    assertThat(chart.locator("a, button, input, [tabindex]")).hasCount(0);
    assertThat(chart.locator("text[aria-hidden=true]")).hasCount(chart.locator("text").count());
  }

  @Test
  void スクリプトが止まっていても_グラフが出る_NFR2_32() {
    Page page = open(DESKTOP_WIDTH, false, testAccounts.loggedInStaff(Role.PURCHASER));
    page.navigate("/staff/projection");

    assertThat(page.locator(CHART + " rect.bar")).hasCount(14);
    assertThat(values(page)).hasCount(14);
    assertThat(page.locator(CHART + " rect.bar").first()).isVisible();
  }

  @Test
  void 受注スタッフにも_同じグラフが出る_BR39_6() {
    Page purchaser = staff(Role.PURCHASER);
    purchaser.navigate("/staff/projection");
    Page clerk = staff(Role.ORDER_CLERK);
    clerk.navigate("/staff/projection");

    assertThat(values(clerk)).hasCount(14);
    assertThat(values(clerk).allTextContents()).isEqualTo(values(purchaser).allTextContents());
    assertThat(clerk.locator(CHART))
        .hasAttribute("aria-label", purchaser.locator(CHART).getAttribute("aria-label"));
  }

  @Test
  void 幅_1280_px_では_画面全体も枠も横にあふれず_14_本と数値と日付が見え_狭い枠では枠の中だけがキーボードで動く_NFR3_9() {
    Page page = staff(Role.PURCHASER);
    page.navigate("/staff/projection");
    Locator scroller = page.getByTestId("chart-scroll");

    assertThat(page.locator(CHART + " rect.bar")).hasCount(14);
    for (int i = 0; i < 14; i++) {
      assertThat(page.locator(CHART + " rect.bar").nth(i)).isVisible();
      assertThat(values(page).nth(i)).isVisible();
      assertThat(page.locator(CHART + " text.date").nth(i)).isVisible();
    }
    assertThat(
            (Boolean)
                scroller.evaluate(
                    "e => e.scrollWidth <= e.clientWidth && "
                        + "document.documentElement.scrollWidth <= innerWidth"))
        .isTrue();

    // 枠の幅が足りないとき（狭い画面の代わりに、枠だけを細くする）
    scroller.evaluate("e => { e.style.maxWidth = '420px'; }");
    assertThat((Boolean) scroller.evaluate("e => e.scrollWidth > e.clientWidth")).isTrue();
    assertThat(page.evaluate("document.documentElement.scrollWidth - innerWidth")).isEqualTo(0);
    assertThat(scroller).hasAttribute("tabindex", "0");
    scroller.focus();
    assertThat(scroller).isFocused();
    page.keyboard().press("ArrowRight", new Keyboard.PressOptions().setDelay(100));
    page.keyboard().press("ArrowRight", new Keyboard.PressOptions().setDelay(100));
    page.waitForFunction(
        "() => document.querySelector('[data-testid=chart-scroll]').scrollLeft > 0");
    assertThat(page.evaluate("document.documentElement.scrollWidth - innerWidth")).isEqualTo(0);
  }

  @Test
  void すべての状態で_axe_の違反がない_NFR2_29() {
    // 不足の日あり（赤バラ。廃棄の日もある）
    Page page = staff(Role.PURCHASER);
    page.navigate("/staff/projection?itemId=" + rose);
    screens.inspect("S-07 グラフ（不足の日あり、廃棄の日あり）", page);

    // 廃棄の日だけ
    long waste = counted("廃棄だけの単品");
    ProjectionScenes.lot(jdbc, waste, "2026-12-19", 20);
    page.navigate("/staff/projection?itemId=" + waste);
    assertThat(page.getByTestId("waste-day")).hasCount(1);
    assertThat(page.getByTestId("no-shortage")).isVisible();
    screens.inspect("S-07 グラフ（廃棄の日だけ）", page);

    // 不足も廃棄もなし
    long calm = counted("どちらもない単品");
    ProjectionScenes.lot(jdbc, calm, "2026-12-21", 20);
    for (LocalDate day = LocalDate.parse("2026-12-22");
        day.isBefore(LocalDate.parse("2026-12-26"));
        day = day.plusDays(1)) {
      ProjectionScenes.order(jdbc, calm, day.toString(), 5, false);
    }
    page.navigate("/staff/projection?itemId=" + calm);
    assertThat(page.getByTestId("no-shortage")).isVisible();
    assertThat(page.getByTestId("no-waste")).isVisible();
    screens.inspect("S-07 グラフ（どちらもなし）", page);

    // すべて 0
    long zero = counted("空の単品");
    page.navigate("/staff/projection?itemId=" + zero);
    assertThat(values(page).first()).hasText("0");
    screens.inspect("S-07 グラフ（すべて 0）", page);

    // すべてマイナス
    long minus = counted("足りない単品");
    for (int i = 0; i < 14; i++) {
      ProjectionScenes.order(
          jdbc, minus, LocalDate.parse("2026-12-21").plusDays(i).toString(), 3, false);
    }
    page.navigate("/staff/projection?itemId=" + minus);
    assertThat(page.locator(CHART + " rect.bar.negative")).hasCount(14);
    screens.inspect("S-07 グラフ（すべてマイナス）", page);

    // グラフを出さない（一度も数えていない単品）
    long notCounted = shop.item("数えていない単品");
    page.navigate("/staff/projection?itemId=" + notCounted);
    assertThat(page.getByTestId("not-counted")).isVisible();
    assertThat(page.locator(CHART)).hasCount(0);
    assertThat(page.getByTestId("chart-section")).hasCount(0);
    screens.inspect("S-07 グラフ（出さない）", page);

    screens.assertAll();
  }
}
