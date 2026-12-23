package bouquet.performance;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.purchasing.NewPurchase;
import bouquet.purchasing.Purchasing;
import bouquet.shared.Actor;
import bouquet.testing.Staff;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import bouquet.testing.Together;
import bouquet.testing.WebClient;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.lang.management.OperatingSystemMXBean;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;

@Tag("u4")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@DisplayName("発注と入荷の速さ（NFR1.16 から NFR1.23、NFR2.10、NFR2.11）")
class PurchasingPerformance {
  private static final LocalDate TODAY = LocalDate.of(2026, 4, 1);
  private static final Actor SATO = Actor.staff(Staff.SATO, true);
  private static final Duration SCREEN_LIMIT = Duration.ofSeconds(2);
  private static final Duration PREVIEW_LIMIT = Duration.ofMillis(1500);
  private static final Duration SHORTAGE_LIMIT = Duration.ofSeconds(3);
  private static final Duration IN_TRANSACTION_LIMIT = Duration.ofMillis(500);
  private static final int PEOPLE = 10;
  private static final int BACKGROUND = 40;
  private static final Pattern KEY = Pattern.compile("name=\"key\"[^>]*value=\"([0-9a-f]{32})\"");

  private static final String FAILED_MARK = "読み込めませんでした";
  private static final AtomicInteger FAILED_KINDS = new AtomicInteger();
  private static final AtomicInteger KEYS = new AtomicInteger(1_000_000);
  private static final OperatingSystemMXBean OS = ManagementFactory.getOperatingSystemMXBean();
  private static final Measurements MEASUREMENTS = new Measurements();
  private static TestDatabase database;
  private static TestApp app;

  @BeforeAll
  static void startApp() {
    database = TestDatabase.durable();
    app = TestApp.web(database.app(), new TestClock("2026-04-01T00:15:00Z"));
    Staff.createSatoWithPassword(app);
    ScaleData.insert(database.asOwner(), TODAY);
    ScaleData.insertPurchases(database.asOwner(), TODAY, 100);
    MEASUREMENTS.note("負荷の平均（始め）: %.2f".formatted(OS.getSystemLoadAverage()));
  }

  @AfterAll
  static void writeResults() throws IOException {
    MEASUREMENTS.note("負荷の平均（終わり）: %.2f".formatted(OS.getSystemLoadAverage()));
    MEASUREMENTS.note("今日の作業で読み込めなかった種類の数: " + FAILED_KINDS.get());
    app.close();
    database.container().stop();
    MEASUREMENTS.write(Path.of("build/reports/performance/u4.md"), "U4 の速さの測定", ScaleData.COUNTS);
  }

  private static String key() {
    return "%032x".formatted(KEYS.incrementAndGet());
  }

  private static WebClient logIn(int person) {
    var browser = new WebClient(app.port());
    browser.get("/login");
    var response =
        browser.post(
            "/login",
            "staffId",
            person == 0 ? Staff.SATO : "load-" + (person % 9 + 1),
            "password",
            Staff.PASSWORD);
    assertThat(response.statusCode()).isIn(302, 303);
    return browser;
  }

  /** 起動した直後の、まだ温まっていない回を測らない。測るのは、使い続けている間の値である（3 回を外す）。 */
  private static void warmUp() {
    var browser = logIn(0);
    for (var path :
        List.of(
            "/purchases",
            "/purchases?status=pending",
            "/purchases?status=overdue",
            "/receipts",
            "/today",
            "/purchases/preview?item=LOAD-001&required=120&date=2026-04-10")) {
      for (var i = 0; i < 3; i++) {
        assertThat(browser.get(path).statusCode()).isEqualTo(200);
      }
    }
  }

  private static void get(WebClient browser, String about, String path) {
    var response = MEASUREMENTS.measure(about, () -> browser.get(path));
    assertThat(response.statusCode()).as(path).isEqualTo(200);
    if (path.startsWith("/today") && response.body().contains(FAILED_MARK)) {
      FAILED_KINDS.incrementAndGet();
    }
  }

  /** 失敗した種類があった回は、合格にしない（打ち切られても 200 で返るため）。 */
  private static void assertNoFailedKinds() {
    assertThat(FAILED_KINDS.get()).as("今日の作業で読み込めなかった種類の数").isZero();
  }

  private static void showScreens(String scale) {
    warmUp();
    var results =
        Together.run(
            PEOPLE,
            person -> {
              var browser = logIn(person);
              for (var round = 0; round < 12; round++) {
                get(browser, scale + "S4 一覧 すべて", "/purchases");
                get(browser, scale + "S4 一覧 入荷待ち", "/purchases?status=pending");
                get(browser, scale + "S4 一覧 未入荷", "/purchases?status=overdue");
                get(browser, scale + "S5 入荷の一覧", "/receipts");
                get(browser, scale + "S2 今日の作業", "/today");
                get(
                    browser,
                    scale + "見込み",
                    "/purchases/preview?item=LOAD-%03d&required=120&date=2026-04-10"
                        .formatted(person));
              }
              return "終わり";
            },
            Duration.ofMinutes(10));
    assertThat(results).containsOnly("終わり");
    MEASUREMENTS.assertWithin(scale + "S4", 100, SCREEN_LIMIT);
    MEASUREMENTS.assertWithin(scale + "S5", 100, SCREEN_LIMIT);
    MEASUREMENTS.assertWithin(scale + "S2", 100, SCREEN_LIMIT);
    MEASUREMENTS.assertWithin(scale + "見込み", 100, PREVIEW_LIMIT);
    assertNoFailedKinds();
  }

  /** 1 人の流れ。記録、確かめ、入荷、結果の画面、取り消し、日付の変更。単品は人ごとに別にする。 */
  private static void flow(
      @Nullable WebClient browser, Purchasing purchasing, int person, String prefix) {
    var item = "LOAD-%03d".formatted(person % ScaleData.ACTIVE_ITEMS);
    var first =
        MEASUREMENTS
            .measure(
                prefix + "記録",
                () ->
                    purchasing.record(
                        SATO, new NewPurchase(item, 50, null, TODAY.plusDays(10), key())))
            .value();
    var second =
        purchasing.record(SATO, new NewPurchase(item, 50, null, TODAY.plusDays(11), key())).value();
    var third =
        purchasing.record(SATO, new NewPurchase(item, 50, null, TODAY.plusDays(12), key())).value();
    if (browser != null) {
      get(browser, prefix + "取り消しの確かめ", "/purchases/%s/cancel".formatted(second.purchaseNumber()));
      get(
          browser,
          prefix + "日付変更の確かめ",
          "/purchases/%s/arrival?date=%s".formatted(third.purchaseNumber(), TODAY.plusDays(14)));
    }
    MEASUREMENTS.measure(
        prefix + "取り消し", () -> purchasing.cancel(SATO, second.purchaseNumber(), 1));

    if (browser != null) {
      var form = browser.get("/purchases/%s/receive".formatted(first.purchaseNumber()));
      var matcher = KEY.matcher(form.body());
      assertThat(matcher.find()).isTrue();
      var response =
          MEASUREMENTS.measure(
              prefix + "入荷の確定（画面）",
              () ->
                  browser.post(
                      "/purchases/%s/receive".formatted(first.purchaseNumber()),
                      "date",
                      TODAY.toString(),
                      "quantity",
                      "100",
                      "version",
                      "1",
                      "key",
                      matcher.group(1)));
      assertThat(response.statusCode()).isEqualTo(303);
      get(browser, prefix + "新しい不足の表示", WebClient.locationOf(response));
    } else {
      MEASUREMENTS.measure(
          prefix + "入荷の確定",
          () ->
              purchasing.receive(
                  SATO,
                  new bouquet.purchasing.NewReceipt(first.purchaseNumber(), 1, TODAY, 100, key())));
    }

    var forTransaction =
        purchasing.record(SATO, new NewPurchase(item, 50, null, TODAY.plusDays(13), key())).value();
    MEASUREMENTS.measure(
        prefix + "入荷の取引",
        () ->
            purchasing.receive(
                SATO,
                new bouquet.purchasing.NewReceipt(
                    forTransaction.purchaseNumber(), 1, TODAY, 100, key())));
  }

  @Test
  @Order(1)
  @DisplayName("入荷待ちと未入荷が 100 件のとき、一覧、今日の作業、見込みが 10 人の同時でも目標の内（NFR1.16、NFR1.20、NFR1.21）")
  void showsScreensWithHundredOpenOrders() {
    showScreens("100件 ");
  }

  @Test
  @Order(2)
  @DisplayName("記録、確かめ、入荷、新しい不足の表示が、10 人の同時でも目標の内（NFR1.17 から NFR1.19、NFR1.22、NFR1.23）")
  void writesWithTenPeople() {
    warmUp();
    var purchasing = app.get(Purchasing.class);
    var results =
        Together.run(
            PEOPLE,
            person -> {
              var browser = logIn(person);
              for (var round = 0; round < 8; round++) {
                flow(browser, purchasing, person * 8 + round, "操作 ");
              }
              return "終わり";
            },
            Duration.ofMinutes(10));
    assertThat(results).containsOnly("終わり");
    MEASUREMENTS.assertWithin("操作 記録", 80, SCREEN_LIMIT);
    MEASUREMENTS.assertWithin("操作 取り消しの確かめ", 80, SCREEN_LIMIT);
    MEASUREMENTS.assertWithin("操作 日付変更の確かめ", 80, SCREEN_LIMIT);
    MEASUREMENTS.assertWithin("操作 取り消し", 80, SCREEN_LIMIT);
    MEASUREMENTS.assertWithin("操作 入荷の確定（画面）", 80, SCREEN_LIMIT);
    MEASUREMENTS.assertWithin("操作 入荷の取引", 80, IN_TRANSACTION_LIMIT);
    MEASUREMENTS.assertWithin("操作 新しい不足の表示", 80, SHORTAGE_LIMIT);
  }

  @Test
  @Order(3)
  @DisplayName("入荷待ちと未入荷が 300 件に増えても、一覧、今日の作業、見込みが目標の内（NFR2.10、NFR2.11）")
  void showsScreensWithThreeHundredOpenOrders() {
    ScaleData.addOpenOrders(database.asOwner(), TODAY, 200);
    showScreens("300件 ");
  }

  @Test
  @Order(4)
  @DisplayName("50 人が同時に働く中でも、社内 10 人の一覧と今日の作業が目標の内（NFR1.15、NFR1.21）")
  void showsScreensWhileFiftyPeopleWork() {
    warmUp();
    var purchasing = app.get(Purchasing.class);
    var results =
        Together.run(
            PEOPLE + BACKGROUND,
            person -> {
              if (person < PEOPLE) {
                var browser = logIn(person);
                for (var round = 0; round < 12; round++) {
                  get(browser, "負荷 S4 一覧", "/purchases?status=pending");
                  get(browser, "負荷 S2 今日の作業", "/today");
                  get(browser, "負荷 S5 入荷の一覧", "/receipts");
                }
              } else {
                // 得意先の代わりに、ログインを使わず、業務の部品で記録、取り消し、入荷を続ける。
                for (var round = 0; round < 4; round++) {
                  flow(null, purchasing, person * 4 + round + 100, "背景 ");
                }
              }
              return "終わり";
            },
            Duration.ofMinutes(10));
    assertThat(results).containsOnly("終わり");
    MEASUREMENTS.assertWithin("負荷 S4", 100, SCREEN_LIMIT);
    MEASUREMENTS.assertWithin("負荷 S2", 100, SCREEN_LIMIT);
    MEASUREMENTS.assertWithin("負荷 S5", 100, SCREEN_LIMIT);
    assertNoFailedKinds();
  }
}
