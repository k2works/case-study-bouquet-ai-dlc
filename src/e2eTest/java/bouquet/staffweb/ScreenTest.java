package bouquet.staffweb;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.catalog.Catalog;
import bouquet.catalog.ItemInput;
import bouquet.catalog.SupplierInput;
import bouquet.shared.Actor;
import bouquet.stockplanning.CheckData;
import bouquet.testing.Fixtures;
import bouquet.testing.Staff;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.PlaywrightException;
import com.microsoft.playwright.assertions.PlaywrightAssertions;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.TestExecutionExceptionHandler;
import org.junit.jupiter.params.Parameter;

/** 本物の仕組みを起動し、Chromium と WebKit で画面を動かすテストの土台。 */
@ExtendWith(ScreenTest.PictureOfFailure.class)
abstract class ScreenTest {
  /** 失敗したときの画面の写真を build/reports/screens/ に残す。写るのは作り物のデータだけ。 */
  static class PictureOfFailure implements TestExecutionExceptionHandler {
    @Override
    public void handleTestExecutionException(ExtensionContext context, Throwable failure)
        throws Throwable {
      var test = (ScreenTest) context.getRequiredTestInstance();
      var name = test.getClass().getSimpleName() + "-" + context.getRequiredTestMethod().getName();
      try {
        test.page.screenshot(
            new Page.ScreenshotOptions()
                .setPath(Path.of("build/reports/screens", name + "-" + test.engine + ".png"))
                .setFullPage(true));
      } catch (PlaywrightException e) {
        // 写真が撮れなくても、もとの失敗を伝える。
        failure.addSuppressed(e);
      }
      throw failure;
    }
  }

  /** 日本時間の 2026年4月1日 9:15。もとの資料の表の初めの日。 */
  static final String NOW = "2026-04-01T00:15:00Z";

  static final Actor SATO = Actor.staff(Staff.SATO, true);

  static TestDatabase database;
  static TestClock clock;
  static TestApp app;
  private static Playwright playwright;
  private static final Map<Engine, Browser> BROWSERS = new EnumMap<>(Engine.class);

  @Parameter Engine engine;

  BrowserContext context;
  Page page;

  /** Chromium は Chrome と Edge、WebKit は Safari の代わり（NFR12.2）。 */
  enum Engine {
    CHROMIUM,
    WEBKIT;

    BrowserType in(Playwright playwright) {
      return this == CHROMIUM ? playwright.chromium() : playwright.webkit();
    }
  }

  @BeforeAll
  static void startApp() {
    database = TestDatabase.migrated();
    clock = new TestClock(NOW);
    app = TestApp.web(database.app(), clock);
    Staff.createSatoWithPassword(app);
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
    Fixtures.clearBusinessData(database.asOwner());
    useContext(contextOptions());
  }

  @AfterEach
  void closeBrowser() {
    context.close();
  }

  static Browser.NewContextOptions contextOptions() {
    return new Browser.NewContextOptions()
        .setLocale("ja-JP")
        .setViewportSize(1280, 800)
        .setBaseURL("http://127.0.0.1:" + app.port());
  }

  /** 別の設定のブラウザに替える。 */
  void useContext(Browser.NewContextOptions options) {
    if (context != null) {
      context.close();
    }
    context =
        BROWSERS.computeIfAbsent(engine, one -> one.in(playwright).launch()).newContext(options);
    page = context.newPage();
    page.setDefaultTimeout(10_000);
  }

  // ---- 画面の操作 ----

  Locator at(String testId) {
    return page.getByTestId(testId);
  }

  Locator field(String label) {
    return page.getByLabel(label, new Page.GetByLabelOptions().setExact(true));
  }

  void logIn() {
    page.navigate("/login");
    at("staff-id").fill(Staff.SATO);
    at("password").fill(Staff.PASSWORD);
    at("log-in").click();
    page.waitForURL("**/basic-info/products");
  }

  void save() {
    at("save").click();
  }

  String focusedTestId() {
    return (String) page.evaluate("document.activeElement.dataset.testid ?? ''");
  }

  // ---- キーボードだけの操作 ----

  void type(String text) {
    page.keyboard().type(text);
  }

  void press(String key) {
    page.keyboard().press(key);
  }

  /** 次の部品へ移るキー。macOS の Safari は、リンクへは Option と Tab で移る。 */
  String tabKey() {
    return engine == Engine.WEBKIT ? "Alt+Tab" : "Tab";
  }

  /** 選択肢を、初めの文字で選ぶ。macOS の矢印は、画面のないブラウザでは出ない小窓を開くため使わない。 */
  void choose(String firstLetter) {
    press(firstLetter);
    PlaywrightAssertions.assertThat(page.locator("select:focus")).not().hasValue("");
  }

  /** Tab だけで、その部品まで進む。 */
  void moveTo(String testId) {
    for (var i = 0; i < 80; i++) {
      press(tabKey());
      if (focusedTestId().equals(testId)) {
        return;
      }
    }
    throw new AssertionError("Tab で進めません: " + testId + "（" + page.url() + "）");
  }

  // ---- 見た目 ----

  /** 画面が横にはみ出していないか。 */
  void assertNoHorizontalOverflow() {
    assertThat((Boolean) page.evaluate("document.documentElement.scrollWidth <= window.innerWidth"))
        .as("横のはみ出しがない: " + page.url())
        .isTrue();
  }

  // ---- 前提 ----

  static String addSupplier(String name) {
    var catalog = app.get(Catalog.class);
    return catalog
        .registerSupplier(SATO, catalog.newSupplierId(), new SupplierInput(name, "03-1111-1111"))
        .value()
        .supplierId();
  }

  static void addItem(String code, String name, String supplierId, int shelfLifeDays) {
    app.get(Catalog.class)
        .registerItem(SATO, code, new ItemInput(name, supplierId, shelfLifeDays, 2, 100))
        .value();
  }

  /** もとの資料と同じ条件の、確認用のデータを BA001 に入れる。命令と同じく、表の持ち主として動かす。 */
  static void addCheckData() {
    try (var commands = TestApp.withoutWeb(database.owner(), clock)) {
      commands
          .get(CheckData.class)
          .add(Actor.system("check-data"), "BA001", LocalDate.parse("2026-04-01"))
          .value();
    }
  }
}
