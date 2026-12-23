package bouquet.performance;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.shared.Actor;
import bouquet.stockplanning.Correction;
import bouquet.stockplanning.Disposal;
import bouquet.stockplanning.InitialStock;
import bouquet.stockplanning.PlanChange;
import bouquet.stockplanning.StockPlanning;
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
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u3")
@DisplayName("在庫予定、廃棄、修正、集計の速さ（NFR1.10 から NFR1.15、NFR2.7）")
class StockPlanningPerformance {
  private static final LocalDate TODAY = LocalDate.of(2026, 4, 1);
  private static final Duration SCREEN_LIMIT = Duration.ofSeconds(2);
  private static final Duration LIST_LIMIT = Duration.ofSeconds(3);
  private static final Duration CALCULATION_LIMIT = Duration.ofSeconds(1);
  private static final Actor SATO = Actor.staff(Staff.SATO, true);
  private static final int PEOPLE = 10;
  private static final int BACKGROUND = 40;

  private static final String FAILED_MARK = "読み込めませんでした";
  private static final AtomicInteger FAILED_KINDS = new AtomicInteger();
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
    MEASUREMENTS.note("負荷の平均（始め）: %.2f".formatted(OS.getSystemLoadAverage()));
  }

  @AfterAll
  static void writeResults() throws IOException {
    MEASUREMENTS.note("負荷の平均（終わり）: %.2f".formatted(OS.getSystemLoadAverage()));
    MEASUREMENTS.note("今日の作業で読み込めなかった種類の数: " + FAILED_KINDS.get());
    app.close();
    database.container().stop();
    MEASUREMENTS.write(Path.of("build/reports/performance/u3.md"), "U3 の速さの測定", ScaleData.COUNTS);
  }

  /** 人と回ごとに別の入荷分を使い、先に変わった断りを混ぜない。 */
  private static String lotOf(int person, int round) {
    var number = person * 20 + round;
    var item = "LOAD-%03d".formatted(number % ScaleData.ACTIVE_ITEMS);
    return "LOAD-D-%s-%d".formatted(item, number / ScaleData.ACTIVE_ITEMS);
  }

  private static WebClient logIn(int person) {
    var browser = new WebClient(app.port());
    browser.get("/login");
    var response =
        browser.post(
            "/login",
            "staffId",
            person == 0 ? Staff.SATO : "load-" + person,
            "password",
            Staff.PASSWORD);
    assertThat(response.statusCode()).isIn(302, 303);
    return browser;
  }

  /** 仕組みを起動した直後の、まだ温まっていない 1 回目を測らない。測るのは、使い続けている間の値である。 */
  private static void warmUp() {
    var browser = logIn(0);
    for (var path : List.of("/forecast?days=90", "/today", "/disposals", "/disposal-rates")) {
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

  private static void changeStock(StockPlanning planning, int person, int round, String prefix) {
    var lotId = lotOf(person, round);
    var lot = planning.findLot(lotId).orElseThrow();
    MEASUREMENTS.measure(
        prefix + "廃棄",
        () ->
            planning.disposeLot(
                SATO, new Disposal(lotId, 1, lot.version(), UUID.randomUUID().toString())));
    var fresh = planning.findLot(lotId).orElseThrow();
    MEASUREMENTS.measure(
        prefix + "修正",
        () ->
            planning.correctLot(
                SATO,
                new Correction(
                    lotId,
                    fresh.remainingQuantity() + 1,
                    Correction.Reason.MISCOUNTED,
                    fresh.version(),
                    UUID.randomUUID().toString())));
    var item = "LOAD-%03d".formatted((person * 3 + round) % ScaleData.ACTIVE_ITEMS);
    MEASUREMENTS.measure(
        prefix + "使い始めの登録",
        () ->
            planning.registerInitialStock(
                SATO,
                new InitialStock(item, TODAY.minusDays(1), 10, UUID.randomUUID().toString())));
  }

  @Test
  @DisplayName("一覧、今日の作業、廃棄の記録を 10 人が同時に開いても、95% が目標の内（NFR1.10、NFR1.11）")
  void showsScreensToTenPeople() {
    warmUp();
    var results =
        Together.run(
            PEOPLE,
            person -> {
              var browser = logIn(person);
              for (var round = 0; round < 12; round++) {
                get(browser, "画面 S3 在庫予定の一覧 90 日", "/forecast?days=90");
                get(browser, "画面 S2 今日の作業", "/today");
                get(browser, "画面 S3-2 期限が来た入荷分", "/disposals");
              }
              return "終わり";
            },
            Duration.ofMinutes(10));
    assertThat(results).containsOnly("終わり");
    MEASUREMENTS.assertWithin("画面 S3 ", 100, LIST_LIMIT);
    MEASUREMENTS.assertWithin("画面 S2 ", 100, SCREEN_LIMIT);
    MEASUREMENTS.assertWithin("画面 S3-2", 100, SCREEN_LIMIT);
    assertNoFailedKinds();
  }

  @Test
  @DisplayName("不足の一覧、試算は 95% が 1 秒以内、廃棄率は 2 秒以内（NFR1.13、NFR1.14）")
  void calculates() {
    var planning = app.get(StockPlanning.class);
    for (var i = 0; i < 120; i++) {
      var shortages =
          MEASUREMENTS.measure(
              "部品 不足の一覧 100 種 90 日", () -> planning.listShortages(null, TODAY, 90));
      assertThat(shortages.isDone()).isTrue();
      var simulated =
          MEASUREMENTS.measure(
              "部品 試算 100 種 90 日",
              () ->
                  planning.simulate(
                      List.of("LOAD-000", "LOAD-001", "LOAD-002"), PlanChange.none(), TODAY, 90));
      assertThat(simulated.isDone()).isTrue();
      var rates =
          MEASUREMENTS.measure(
              "集計 廃棄率 1 年", () -> planning.getDisposalRates(TODAY.minusDays(364), TODAY));
      assertThat(rates.isDone()).isTrue();
    }
    MEASUREMENTS.assertWithin("部品 不足の一覧", 100, CALCULATION_LIMIT);
    MEASUREMENTS.assertWithin("部品 試算", 100, CALCULATION_LIMIT);
    MEASUREMENTS.assertWithin("集計", 100, SCREEN_LIMIT);
  }

  @Test
  @DisplayName("廃棄、修正、使い始めの登録は、10 人が同時でも 95% が 2 秒以内（NFR1.12）")
  void changesStockWithTenPeople() {
    var planning = app.get(StockPlanning.class);
    var results =
        Together.run(
            PEOPLE,
            person -> {
              for (var round = 0; round < 20; round++) {
                changeStock(planning, person, round, "操作 ");
              }
              return "終わり";
            },
            Duration.ofMinutes(10));
    assertThat(results).containsOnly("終わり");
    MEASUREMENTS.assertWithin("操作 ", 200, SCREEN_LIMIT);
  }

  @Test
  @DisplayName("50 人が同時に働く中でも、社内 10 人の一覧と今日の作業が目標の内（NFR1.15）")
  void showsScreensWhileFiftyPeopleWork() {
    warmUp();
    var planning = app.get(StockPlanning.class);
    var results =
        Together.run(
            PEOPLE + BACKGROUND,
            person -> {
              if (person < PEOPLE) {
                var browser = logIn(person);
                for (var round = 0; round < 12; round++) {
                  get(browser, "負荷 S3 在庫予定の一覧 90 日", "/forecast?days=90");
                  get(browser, "負荷 S2 今日の作業", "/today");
                  get(browser, "負荷 S3-4 廃棄率", "/disposal-rates");
                }
              } else {
                // 得意先の注文の代わりに、入荷分と在庫の変更、不足の確かめを続ける。
                for (var round = 0; round < 6; round++) {
                  changeStock(planning, person, round, "背景 ");
                  MEASUREMENTS.measure("背景 不足の一覧", () -> planning.listShortages(null, TODAY, 90));
                }
              }
              return "終わり";
            },
            Duration.ofMinutes(10));
    assertThat(results).containsOnly("終わり");
    MEASUREMENTS.assertWithin("負荷 S3 ", 100, LIST_LIMIT);
    MEASUREMENTS.assertWithin("負荷 S2", 100, SCREEN_LIMIT);
    MEASUREMENTS.assertWithin("負荷 S3-4", 100, SCREEN_LIMIT);
    assertNoFailedKinds();
  }
}
