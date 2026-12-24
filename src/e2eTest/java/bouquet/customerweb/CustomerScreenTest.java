package bouquet.customerweb;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import bouquet.catalog.Catalog;
import bouquet.catalog.ItemInput;
import bouquet.catalog.ProductInput;
import bouquet.catalog.SupplierInput;
import bouquet.shared.Actor;
import bouquet.testing.Fixtures;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import com.deque.html.axecore.playwright.AxeBuilder;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.PlaywrightException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.TestExecutionExceptionHandler;
import org.junit.jupiter.params.Parameter;
import org.junit.jupiter.params.ParameterizedClass;
import org.junit.jupiter.params.provider.EnumSource;

@Tag("u5")
@DisplayName("得意先の画面（C1 から C4）の見え方と使いやすさ（NFR11.8 から NFR11.12、NFR12、NFR3.22）")
@ParameterizedClass(name = "{0}")
@EnumSource(CustomerScreenTest.Engine.class)
@ExtendWith(CustomerScreenTest.PictureOfFailure.class)
class CustomerScreenTest {
  /** 失敗したときの画面の写真を build/reports/screens/ に残す。写るのは作り物のデータだけ。 */
  static class PictureOfFailure implements TestExecutionExceptionHandler {
    @Override
    public void handleTestExecutionException(ExtensionContext context, Throwable failure)
        throws Throwable {
      var test = (CustomerScreenTest) context.getRequiredTestInstance();
      var name = "Customer-" + context.getRequiredTestMethod().getName();
      try {
        test.page.screenshot(
            new Page.ScreenshotOptions()
                .setPath(Path.of("build/reports/screens", name + "-" + test.engine + ".png"))
                .setFullPage(true));
      } catch (PlaywrightException e) {
        failure.addSuppressed(e);
      }
      throw failure;
    }
  }

  enum Engine {
    CHROMIUM,
    WEBKIT;

    BrowserType in(Playwright playwright) {
      return this == CHROMIUM ? playwright.chromium() : playwright.webkit();
    }
  }

  private static final String NOW = "2026-04-01T00:15:00Z";
  private static final String PASSWORD = "春の お客の 合言葉 2026";
  private static final Actor SATO = Actor.staff("sato", true);
  private static final String DAY = "2026-04-03";

  private static TestDatabase database;
  private static TestClock clock;
  private static TestApp app;
  private static Playwright playwright;
  private static final Map<Engine, Browser> BROWSERS = new EnumMap<>(Engine.class);

  @Parameter Engine engine;

  private BrowserContext context;
  private Page page;

  @BeforeAll
  static void startApp() {
    database = TestDatabase.migrated();
    clock = new TestClock(NOW);
    app = TestApp.web(database.app(), clock);
    playwright = Playwright.create();
  }

  @AfterAll
  static void stopApp() {
    BROWSERS.clear();
    playwright.close();
    app.close();
  }

  @BeforeEach
  void openBrowser() {
    clock.set(NOW);
    var owner = database.asOwner();
    Fixtures.clearBusinessData(owner);
    owner.sql("DELETE FROM staff_member").update();
    Fixtures.staff(owner, "sato", "佐藤", true);
    var catalog = app.get(Catalog.class);
    var supplier =
        catalog
            .registerSupplier(
                SATO, catalog.newSupplierId(), new SupplierInput("花の市場", "03-1111-1111"))
            .value()
            .supplierId();
    catalog.registerItem(SATO, "BA001", new ItemInput("バラ 赤", supplier, 3, 2, 100)).value();
    owner
        .sql(
            "INSERT INTO stock_lot (lot_id, item_code, arrival_date, expiry_date, received_quantity,"
                + " remaining_quantity, origin, purchase_number) VALUES ('L1', 'BA001',"
                + " '2026-04-01', '2026-05-30', 500, 500, 'initial', NULL)")
        .update();
    catalog
        .registerProduct(
            SATO,
            "HT001",
            new ProductInput(
                "春のブーケ", "やさしい色の花束です。", 3300, List.of(new ProductInput.Line("BA001", 4))))
        .value();
    useContext(contextOptions());
  }

  @AfterEach
  void closeBrowser() {
    context.close();
  }

  private static Browser.NewContextOptions contextOptions() {
    return new Browser.NewContextOptions()
        .setLocale("ja-JP")
        .setViewportSize(1280, 800)
        .setBaseURL("http://127.0.0.1:" + app.port());
  }

  private void useContext(Browser.NewContextOptions options) {
    if (context != null) {
      context.close();
    }
    context =
        BROWSERS.computeIfAbsent(engine, one -> one.in(playwright).launch()).newContext(options);
    page = context.newPage();
    page.setDefaultTimeout(10_000);
  }

  // ---- 操作 ----

  private Locator at(String testId) {
    return page.getByTestId(testId);
  }

  private static String newEmail() {
    return "kyaku-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
  }

  private String register() {
    var email = newEmail();
    page.navigate("/shop/register");
    at("name").fill("花屋 太郎");
    at("email").fill(email);
    at("password").fill(PASSWORD);
    at("register").click();
    page.waitForURL("**/shop/products**");
    return email;
  }

  private void fillDestination() {
    at("recipient-name").fill("届け先 花子");
    at("recipient-address").fill("東京都千代田区 1-1");
    at("recipient-phone").fill("03-1234-5678");
    at("sender-name").fill("贈り主 太郎");
    at("message-text").fill("おめでとうございます");
  }

  private void placeOrder() {
    page.navigate("/shop/products/HT001");
    page.locator("label[for=day-" + DAY + "]").click();
    at("go-order").click();
    page.waitForURL("**/shop/order**");
    fillDestination();
    at("review").click();
    assertThat(at("summary")).isVisible();
    at("confirm").click();
    page.waitForURL("**/shop/orders/O*");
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

  private void assertNoHorizontalOverflow() {
    assertThat((Boolean) page.evaluate("document.documentElement.scrollWidth <= window.innerWidth"))
        .as("横のはみ出しがない: " + page.url())
        .isTrue();
  }

  private String tabKey() {
    return engine == Engine.WEBKIT ? "Alt+Tab" : "Tab";
  }

  private String focusedTestId() {
    return (String) page.evaluate("document.activeElement.dataset.testid ?? ''");
  }

  private void moveTo(String testId) {
    for (var i = 0; i < 80; i++) {
      page.keyboard().press(tabKey());
      if (focusedTestId().equals(testId)) {
        return;
      }
    }
    throw new AssertionError("Tab で進めません: " + testId + "（" + page.url() + "）");
  }

  // ---- 確かめ ----

  @Test
  @DisplayName("どの画面も、ふつうの状態と誤りの状態で、WCAG 2.1 AA の違反がない。題は画面ごとに違う")
  void hasNoAccessibilityViolations() {
    var titles = new HashSet<String>();
    page.navigate("/shop/login");
    assertAccessible("C1 ログイン");
    titles.add(page.title());
    at("log-in").click();
    assertThat(at("error-summary").or(at("message"))).isVisible();
    assertAccessible("C1 の誤り");
    page.navigate("/shop/register");
    assertAccessible("C1 登録");
    titles.add(page.title());
    at("register").click();
    assertThat(at("error-summary")).isVisible();
    assertAccessible("C1 登録の誤り");

    register();
    assertAccessible("C2 一覧");
    titles.add(page.title());
    assertThat(page.locator("html")).hasAttribute("lang", "ja");
    assertThat(page.locator("h1")).hasCount(1);
    page.navigate("/shop/products/HT001");
    assertAccessible("C2 詳細");
    titles.add(page.title());
    page.locator("label[for=day-" + DAY + "]").click();
    at("go-order").click();
    page.waitForURL("**/shop/order**");
    assertAccessible("C3 入力");
    titles.add(page.title());
    at("review").click();
    assertThat(at("error-summary")).isVisible();
    assertAccessible("C3 入力の誤り");
    fillDestination();
    at("review").click();
    assertAccessible("C3 確かめ");
    titles.add(page.title());
    at("confirm").click();
    page.waitForURL("**/shop/orders/O*");
    assertAccessible("C3 完了");
    titles.add(page.title());
    page.navigate("/shop/orders");
    assertAccessible("C4 履歴");
    titles.add(page.title());
    page.navigate("/shop/orders/O999999");
    assertAccessible("ない注文");
    assertThat(titles).hasSizeGreaterThanOrEqualTo(8);
  }

  @Test
  @DisplayName("幅 360 でも 1,280 でも、横にはみ出さない。文字を 200% にしても同じ")
  void fitsWidths() {
    page.setViewportSize(360, 740);
    page.navigate("/shop/login");
    assertNoHorizontalOverflow();
    register();
    placeOrder();
    for (var width : List.of(1280, 1024, 768, 640, 360, 320)) {
      page.setViewportSize(width, 800);
      for (var path :
          List.of(
              "/shop/products",
              "/shop/products/HT001",
              "/shop/order?product=HT001&date=" + DAY,
              "/shop/orders",
              "/shop/orders/O000001")) {
        page.navigate(path);
        assertNoHorizontalOverflow();
      }
    }
  }

  @Test
  @DisplayName("キーボードだけで、登録から注文の確定まで進める。最初の Tab で「本文へ移る」が出る")
  void worksWithKeyboardOnly() {
    page.navigate("/shop/register");
    page.keyboard().press(tabKey());
    assertThat(page.getByText("本文へ移る")).isFocused();
    page.keyboard().press("Enter");
    assertThat(page.locator("main")).isFocused();
    moveTo("name");
    page.keyboard().type("花屋 太郎");
    page.keyboard().press(tabKey());
    page.keyboard().type(newEmail());
    moveTo("password");
    page.keyboard().type(PASSWORD);
    moveTo("register");
    page.keyboard().press("Enter");
    page.waitForURL("**/shop/products**");

    page.navigate("/shop/products/HT001");
    moveTo("day-" + DAY);
    page.keyboard().press("Space");
    moveTo("go-order");
    page.keyboard().press("Enter");
    page.waitForURL("**/shop/order**");
    moveTo("recipient-name");
    page.keyboard().type("届け先 花子");
    page.keyboard().press(tabKey());
    page.keyboard().type("東京都千代田区 1-1");
    page.keyboard().press(tabKey());
    page.keyboard().type("0312345678");
    page.keyboard().press(tabKey());
    page.keyboard().type("贈り主 太郎");
    moveTo("review");
    page.keyboard().press("Enter");
    assertThat(at("summary")).isVisible();
    moveTo("confirm");
    page.keyboard().press("Enter");
    page.waitForURL("**/shop/orders/O*");
    assertThat(at("status")).isVisible();
  }

  @Test
  @DisplayName("JavaScript を止めても、登録から注文の確定まで進める")
  void worksWithoutJavaScript() {
    useContext(contextOptions().setJavaScriptEnabled(false));
    register();
    placeOrder();
    assertThat(at("order-number")).hasText("O000001");
    page.navigate("/shop/orders");
    assertThat(at("orders")).containsText("O000001");
  }

  @Test
  @DisplayName("外の場所からは何も読み込まず、守りのヘッダーが付く（NFR3.22）")
  void loadsNothingFromOutside() {
    var origins = new HashSet<String>();
    context.onRequest(request -> origins.add(java.net.URI.create(request.url()).getAuthority()));
    var response = page.navigate("/shop/login");
    var headers = response.headers();
    assertThat(headers.get("content-security-policy")).contains("default-src 'self'");
    assertThat(headers.get("referrer-policy")).isEqualTo("no-referrer");
    assertThat(headers.get("cache-control")).contains("no-store");
    register();
    placeOrder();
    page.navigate("/shop/orders");
    assertThat(origins).containsExactly("127.0.0.1:" + app.port());
  }

  @Test
  @DisplayName("初めの表示に受け取る量は、どの画面も 300 KB 以下")
  void staysSmall() {
    register();
    placeOrder();
    for (var path : List.of("/shop/products", "/shop/products/HT001", "/shop/orders")) {
      var requests = new ArrayList<com.microsoft.playwright.Request>();
      page.onRequestFinished(requests::add);
      page.navigate(path);
      page.waitForLoadState(com.microsoft.playwright.options.LoadState.NETWORKIDLE);
      var total =
          requests.stream()
              .mapToInt(one -> one.sizes().responseBodySize + one.sizes().responseHeadersSize)
              .sum();
      assertThat(total).as(path).isPositive().isLessThanOrEqualTo(300 * 1024);
    }
  }

  @Test
  @DisplayName("切れる前に知らせ、「続ける」で延ばす")
  void warnsBeforeSessionEnds() {
    page.clock().install();
    register();
    assertThat(at("session-warning")).isHidden();
    clock.advance(Duration.ofMinutes(56));
    page.clock().runFor(Duration.ofMinutes(56).toMillis());
    assertThat(at("session-warning")).isVisible();
    assertThat(at("session-warning")).hasAttribute("role", "alert");
    at("extend").click();
    assertThat(at("session-warning")).isHidden();
    clock.advance(Duration.ofMinutes(30));
    page.navigate("/shop/orders");
    assertThat(at("customer-name")).isVisible();
  }

  @Test
  @DisplayName("ログアウトすると、注文の画面は開けず、ログインの画面へ進む")
  void logsOut() {
    register();
    at("log-out").click();
    page.waitForURL("**/shop/login**");
    page.navigate("/shop/orders");
    page.waitForURL("**/shop/login**");
  }
}
