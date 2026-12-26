package bouquet.staffweb;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import bouquet.accounts.Accounts;
import bouquet.catalog.Catalog;
import bouquet.catalog.ProductInput;
import bouquet.shared.Actor;
import bouquet.testing.Staff;
import bouquet.testing.TestApp;
import com.deque.html.axecore.playwright.AxeBuilder;
import com.microsoft.playwright.Request;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedClass;
import org.junit.jupiter.params.provider.EnumSource;

@Tag("u1")
@DisplayName("共通の枠と、使いやすさ（NFR1.5、NFR11、NFR12、BR3.8、BR5.9）")
@ParameterizedClass(name = "{0}")
@EnumSource(ScreenTest.Engine.class)
class SharedScreenTest extends ScreenTest {
  private static final List<String> STAFF_SCREENS =
      List.of(
          "/basic-info/products",
          "/basic-info/items",
          "/basic-info/suppliers",
          "/basic-info/products/new",
          "/basic-info/items/new",
          "/basic-info/suppliers/new",
          "/basic-info/products/HT001/edit",
          "/basic-info/items/BA001/edit",
          "/items/BA001/forecast?days=90");

  private static void addEverything() {
    var supplier = addSupplier("花の市場");
    addItem("BA001", "バラ 赤", supplier, 3);
    for (var i = 1; i <= 60; i++) {
      addItem("F%03d".formatted(i), "花 " + i, supplier, 3);
    }
    app.get(Catalog.class)
        .registerProduct(
            SATO,
            "HT001",
            new ProductInput("春のブーケ", "説明", 3300, List.of(new ProductInput.Line("BA001", 4))))
        .value();
    addCheckData();
  }

  private void logInWithTemporaryPassword() {
    var temporary =
        app.get(Accounts.class)
            .reissueAdminPassword(Actor.system("reset-admin-password"), Staff.SATO)
            .value()
            .password()
            .reveal();
    page.navigate("/login");
    at("staff-id").fill(Staff.SATO);
    at("password").fill(temporary);
    at("log-in").click();
    page.waitForURL("**/password**");
  }

  private void decidePassword() {
    at("new-password").fill(Staff.PASSWORD);
    at("new-password-again").fill(Staff.PASSWORD);
    at("decide-password").click();
    page.waitForURL("**/basic-info/**");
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
  @DisplayName("どの画面も、ふつうの状態と誤りの状態で、WCAG 2.1 AA の違反がない。題は画面ごとに違う（NFR11.1）")
  void hasNoAccessibilityViolations() {
    addEverything();
    page.navigate("/login?reason=not-logged-in");
    assertAccessible("S1");
    at("log-in").click();
    assertThat(at("error-summary")).isVisible();
    assertAccessible("S1 の誤り");
    logInWithTemporaryPassword();
    assertAccessible("S1-2");
    at("new-password").fill("短い");
    at("decide-password").click();
    assertThat(at("error-summary")).isVisible();
    assertAccessible("S1-2 の誤り");
    decidePassword();

    var titles = new HashSet<String>();
    for (var path : STAFF_SCREENS) {
      page.navigate(path);
      // 荷が重いと、遷移が終わる前の画面の題を読むことがあった。着いた画面の URL を待ってから読む。
      assertThat(page)
          .hasURL(java.util.regex.Pattern.compile(".*" + path.replace("?", "\\?") + "$"));
      assertAccessible(path);
      titles.add(page.title());
      assertThat(page.locator("html")).hasAttribute("lang", "ja");
      assertThat(page.locator("h1")).hasCount(1);
    }
    assertThat(titles).hasSize(STAFF_SCREENS.size());

    for (var kind : List.of("products", "items", "suppliers")) {
      page.navigate("/basic-info/" + kind + "/new");
      save();
      assertThat(at("error-summary")).isVisible();
      assertAccessible(kind + " の誤り");
    }
    page.navigate("/nowhere");
    assertAccessible("ない画面");
  }

  @Test
  @DisplayName("幅 360 でも 1,280 でも、横にはみ出さない。文字を 200% にしても同じ（NFR12.1）")
  void fitsWidths() {
    addEverything();
    page.setViewportSize(360, 740);
    page.navigate("/login?reason=session-expired");
    assertNoHorizontalOverflow();
    logInWithTemporaryPassword();
    assertNoHorizontalOverflow();
    decidePassword();
    // 1,280 を 200% に拡大した幅、400% に拡大した幅も、あわせて見る。
    for (var width : List.of(1280, 1024, 768, 640, 360, 320)) {
      page.setViewportSize(width, 800);
      for (var path : STAFF_SCREENS) {
        page.navigate(path);
        assertNoHorizontalOverflow();
      }
    }
  }

  @Test
  @DisplayName("最初の Tab で「本文へ移る」を出し、本文へ移れる。今いるメニューを示す")
  void offersSkipLink() {
    logIn();
    page.navigate("/basic-info/items");
    page.keyboard().press(engine == Engine.WEBKIT ? "Alt+Tab" : "Tab");
    assertThat(page.getByText("本文へ移る")).isFocused();
    assertThat(page.getByText("本文へ移る")).isInViewport();
    page.keyboard().press("Enter");
    assertThat(page.locator("main")).isFocused();
    assertThat(page.locator("nav.menu a[aria-current=page]")).hasText("基本情報");
    assertThat(page.locator("nav.menu a"))
        .hasText(
            new String[] {
              "今日の作業", "在庫予定", "発注", "入荷", "受注", "得意先", "結束と出荷", "基本情報", "担当者", "操作の記録"
            });
  }

  @Test
  @DisplayName("初めの表示に受け取る量は、どの画面も 300 KB 以下（NFR1.5）")
  void staysSmall() {
    addEverything();
    for (var path : List.of("/basic-info/items", "/items/BA001/forecast?days=90")) {
      // 何も覚えていないブラウザで開く。
      useContext(contextOptions());
      logIn();
      context.clearCookies();
      useContext(contextOptions().setStorageState(loggedInState()));
      var requests = new ArrayList<Request>();
      page.onRequestFinished(requests::add);
      page.navigate(path);
      page.waitForLoadState(com.microsoft.playwright.options.LoadState.NETWORKIDLE);
      var total =
          requests.stream()
              .mapToInt(one -> one.sizes().responseBodySize + one.sizes().responseHeadersSize)
              .sum();
      System.out.println(
          "初めの表示 " + engine + " " + path + ": " + requests.size() + " 個、" + total + " バイト");
      assertThat(requests.size()).isGreaterThan(1);
      assertThat(total).isPositive().isLessThanOrEqualTo(300 * 1024);
    }
  }

  private String loggedInState() {
    logIn();
    return context.storageState();
  }

  @Test
  @DisplayName("切れる 5 分前に知らせ、「続ける」で延ばす。ほかの画面で操作していたら出さない（BR3.8）")
  void warnsBeforeSessionEnds() {
    page.clock().install();
    logIn();
    assertThat(at("session-warning")).isHidden();

    // この画面を開いたまま、別の画面で 4 時間後に操作した。
    clock.advance(Duration.ofHours(4));
    var other = context.newPage();
    other.navigate("/basic-info/items");
    other.close();
    clock.advance(Duration.ofMinutes(3 * 60 + 56));
    page.clock().runFor(Duration.ofMinutes(7 * 60 + 56).toMillis());
    page.waitForTimeout(200);
    assertThat(at("session-warning")).isHidden();

    clock.advance(Duration.ofHours(4));
    page.clock().runFor(Duration.ofHours(4).toMillis());
    assertThat(at("session-warning")).isVisible();
    assertThat(at("session-warning")).containsText("まもなくログインが切れます");
    assertThat(at("session-warning")).hasAttribute("role", "alert");

    at("extend").click();
    assertThat(at("session-warning")).isHidden();
    clock.advance(Duration.ofHours(1));
    page.navigate("/basic-info/items");
    assertThat(at("staff-name")).isVisible();
  }

  @Test
  @DisplayName("「表示する」でパスワードを見られ、状態が伝わる")
  void showsPassword() {
    logInWithTemporaryPassword();
    at("new-password").fill("見たい文字");
    assertThat(at("new-password")).hasAttribute("type", "password");
    assertThat(at("show-password")).hasAttribute("aria-pressed", "false");
    at("show-password").click();
    assertThat(at("new-password")).hasAttribute("type", "text");
    assertThat(at("show-password")).hasAttribute("aria-pressed", "true");
    decidePassword();
  }

  @Test
  @DisplayName("読み込みが 1 秒を超えたら「読み込んでいます」と示す")
  void showsLoading() {
    logIn();
    page.route("**/basic-info/items", route -> {});
    // 読み込みの途中は Playwright が待つため、画面の中で時刻ごとの見え方を集める。
    var shown =
        page.evaluate(
            """
            async () => {
              const loading = document.getElementById('loading');
              const seen = () => loading.checkVisibility() ? loading.textContent : '';
              const wait = (time) => new Promise((done) => setTimeout(done, time));
              document.getElementById('tab-items').click();
              await wait(500);
              const early = seen();
              await wait(800);
              return [early, seen()];
            }
            """);
    assertThat(shown).isEqualTo(List.of("", "読み込んでいます"));
  }

  @Test
  @DisplayName("確認用の日付で起動したら、すべての画面の上に示す（BR5.9）")
  void showsSpecifiedDate() {
    assertThat(page.locator("body")).isVisible();
    page.navigate("/login");
    assertThat(at("date-notice")).hasCount(0);
    try (var dated = TestApp.web(database.app(), clock, "bouquet.business-date=2026-04-01")) {
      useContext(contextOptions().setBaseURL("http://127.0.0.1:" + dated.port()));
      page.navigate("/login");
      assertThat(at("date-notice")).hasText("確認用の日付で動いています: 今日は 4月1日（水）です。");
      logIn();
      assertThat(at("date-notice")).isVisible();
    }
  }
}
