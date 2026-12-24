package bouquet.performance;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.ordering.SweepThrottle;
import bouquet.testing.Staff;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import bouquet.testing.TestLog;
import bouquet.testing.Together;
import bouquet.testing.WebClient;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryType;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;

/**
 * 得意先の入口と受注の速さ（NFR1.24 から NFR1.30、NFR2.15、NFR4.10、NFR7.19）。Step 56、57、58。
 *
 * <p>ヒープを {@code -Xmx614m} に固定して測るときは、{@code ./gradlew perfTest -PperfHeap=614m --tests
 * '*OrderingPerformance'} で動かす。
 */
@Tag("u5")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@DisplayName("得意先の入口と受注の速さ（NFR1.24 から NFR1.30）")
class OrderingPerformance {
  private static final LocalDate TODAY = LocalDate.of(2026, 4, 1);
  private static final Duration TWO_SECONDS = Duration.ofSeconds(2);
  private static final Duration THREE_SECONDS = Duration.ofSeconds(3);
  private static final int CUSTOMERS = 50;
  private static final Pattern KEY =
      Pattern.compile("name=\"submissionKey\"[^>]*value=\"([^\"]+)\"");
  private static final Measurements MEASUREMENTS = new Measurements();
  private static final AtomicLong PEAK_HEAP = new AtomicLong();
  private static final AtomicLong PEAK_LIVE_HEAP = new AtomicLong();
  private static volatile java.util.List<String> orderable = java.util.List.of();
  private static final AtomicBoolean SAMPLING = new AtomicBoolean(true);
  private static final AtomicInteger NEW_CUSTOMERS = new AtomicInteger();
  private static final AtomicInteger CONFIRMED = new AtomicInteger();
  private static final AtomicInteger REFUSED = new AtomicInteger();

  private static TestDatabase database;
  private static TestApp app;
  private static Path logDirectory;

  @BeforeAll
  static void start() throws IOException {
    logDirectory = Files.createTempDirectory(Path.of("build"), "perf-u5-log");
    database = TestDatabase.durable();
    app =
        TestApp.web(
            database.app(),
            new TestClock("2026-04-01T00:15:00Z"),
            "bouquet.log-directory=" + logDirectory);
    Staff.createSatoWithPassword(app);
    ScaleData.insert(database.asOwner(), TODAY);
    orderable =
        database
            .asOwner()
            .sql(
                "SELECT product_code FROM product p WHERE is_active AND NOT EXISTS ("
                    + "SELECT 1 FROM product_recipe_line l JOIN item i USING (item_code)"
                    + " WHERE l.product_code = p.product_code AND NOT i.is_active)"
                    + " ORDER BY product_code")
            .query(String.class)
            .list();
    assertThat(orderable).isNotEmpty();
    MEASUREMENTS.note("負荷の平均（始め）: %.2f".formatted(load()));
    MEASUREMENTS.note(
        "ヒープの上限（Runtime.maxMemory）: %d MiB".formatted(Runtime.getRuntime().maxMemory() >> 20));
    Thread.ofPlatform()
        .daemon()
        .start(() -> {
          while (SAMPLING.get()) {
            var used =
                ManagementFactory.getMemoryPoolMXBeans().stream()
                    .filter(pool -> pool.getType() == MemoryType.HEAP)
                    .mapToLong(pool -> pool.getUsage().getUsed())
                    .sum();
            PEAK_HEAP.accumulateAndGet(used, Math::max);
            var live =
                ManagementFactory.getMemoryPoolMXBeans().stream()
                    .filter(pool -> pool.getType() == MemoryType.HEAP)
                    .map(pool -> pool.getCollectionUsage())
                    .filter(java.util.Objects::nonNull)
                    .mapToLong(usage -> usage.getUsed())
                    .sum();
            PEAK_LIVE_HEAP.accumulateAndGet(live, Math::max);
            try {
              Thread.sleep(50);
            } catch (InterruptedException e) {
              Thread.currentThread().interrupt();
              return;
            }
          }
        });
  }

  @AfterAll
  static void finish() throws IOException {
    SAMPLING.set(false);
    MEASUREMENTS.note("負荷の平均（終わり）: %.2f".formatted(load()));
    MEASUREMENTS.note(
        "ヒープの使用量の最大: %d MiB（集めていない不要な物も含む）、直前の掃除の後に残った量の最大: %d MiB（上限の 60%% は %d MiB）"
            .formatted(
                PEAK_HEAP.get() >> 20,
                PEAK_LIVE_HEAP.get() >> 20,
                (long) (Runtime.getRuntime().maxMemory() * 0.6) >> 20));
    MEASUREMENTS.note("確定できた件数: %d、断られた件数: %d".formatted(CONFIRMED.get(), REFUSED.get()));
    var log = TestLog.read(logDirectory);
    var rejected = log.events("order.rejected");
    var lockTimeouts =
        rejected.stream()
            .filter(line -> "lock-timeout".equals(line.get("reason").asString()))
            .count();
    MEASUREMENTS.note("lock-timeout の件数: " + lockTimeouts);
    var confirmed = log.events("order.confirmed");
    MEASUREMENTS.note(
        "order.confirmed の件数 %d、txMillis の平均 %.1f、waitMillis の最大 %d"
            .formatted(
                confirmed.size(),
                confirmed.stream()
                    .mapToLong(line -> line.get("txMillis").asLong())
                    .average()
                    .orElse(0),
                confirmed.stream()
                    .mapToLong(line -> line.get("waitMillis").asLong())
                    .max()
                    .orElse(0)));
    var verified = log.events("passwords.verified");
    MEASUREMENTS.note(
        "passwords.verified の件数 %d、枠の待ちの最大 %d ミリ秒"
            .formatted(
                verified.size(),
                verified.stream()
                    .mapToLong(line -> line.get("waitMillis").asLong())
                    .max()
                    .orElse(0)));
    app.close();
    database.container().stop();
    MEASUREMENTS.write(Path.of("build/reports/performance/u5.md"), "U5 の速さの測定", ScaleData.COUNTS);
  }

  private static double load() {
    return ManagementFactory.getOperatingSystemMXBean().getSystemLoadAverage();
  }

  private static String enc(String value) {
    return URLEncoder.encode(value, StandardCharsets.UTF_8);
  }

  private static String email(int person) {
    return "load-%d@example.com".formatted(person * 10 + 1);
  }

  private static WebClient logIn(int person) {
    var browser = new WebClient(app.port());
    browser.get("/shop/login");
    var response =
        MEASUREMENTS.measure(
            "C ログイン",
            () -> browser.post("/shop/login", "email", email(person), "password", Staff.PASSWORD));
    assertThat(response.statusCode()).isEqualTo(303);
    browser.get("/shop/products");
    return browser;
  }

  private static WebClient staff() {
    var browser = new WebClient(app.port());
    var response = browser.logIn(Staff.SATO, Staff.PASSWORD);
    assertThat(response.statusCode()).isIn(302, 303);
    return browser;
  }

  private static void get(WebClient browser, String about, String path) {
    var response = MEASUREMENTS.measure(about, () -> browser.get(path));
    assertThat(response.statusCode()).as(path).isEqualTo(200);
  }

  /** 1 人の得意先の流れ。一覧、暦、下書き、確かめ、確定（または断り）、履歴、完了。 */
  private static void customerFlow(WebClient browser, int person, int round) {
    var product = orderable.get((person + round) % orderable.size());
    get(browser, "C 花束の一覧", "/shop/products");
    get(browser, "C 暦", "/shop/products/" + product);
    var date = TODAY.plusDays(30 + (person * 3 + round) % 50).toString();
    var fields =
        new String[] {
          "productCode",
          product,
          "deliveryDate",
          date,
          "recipientName",
          "届け先 太郎",
          "recipientAddress",
          "東京都千代田区 1-1",
          "recipientPhone",
          "03-1234-5678",
          "senderName",
          "贈り主 花子",
          "message",
          "おめでとう"
        };
    MEASUREMENTS.measure("C 下書きの保存", () -> browser.post("/shop/order/draft", fields));
    browser.get("/shop/order");
    var review = MEASUREMENTS.measure("C 確かめ", () -> browser.post("/shop/order/review", fields));
    var matcher = KEY.matcher(review.body());
    if (!matcher.find()) {
      return;
    }
    var all = new String[fields.length + 2];
    all[0] = "submissionKey";
    all[1] = matcher.group(1);
    System.arraycopy(fields, 0, all, 2, fields.length);
    browser.get("/shop/order");
    var placed = MEASUREMENTS.measure("C 確定", () -> browser.post("/shop/order", all));
    if (placed.statusCode() == 303) {
      CONFIRMED.incrementAndGet();
      get(browser, "C 完了", WebClient.locationOf(placed));
    } else {
      REFUSED.incrementAndGet();
      MEASUREMENTS.measure("C 断りの案内", () -> placed);
    }
    get(browser, "C 履歴", "/shop/orders");
  }

  @Test
  @Order(1)
  @DisplayName("パスワードの確かめ: 同時 50 件の登録とログインの 95% が 2 秒以内（NFR1.27、NFR4.10）")
  void passwordsUnderLoad() {
    var results =
        Together.run(
            CUSTOMERS,
            person -> {
              var browser = new WebClient(app.port());
              browser.get("/shop/register");
              var id = NEW_CUSTOMERS.incrementAndGet();
              var response =
                  MEASUREMENTS.measure(
                      "C 登録",
                      () ->
                          browser.post(
                              "/shop/register",
                              "name",
                              "測定 " + id,
                              "email",
                              "measure-%d@example.com".formatted(id),
                              "password",
                              Staff.PASSWORD));
              assertThat(response.statusCode()).isEqualTo(303);
              logIn(person);
              return "終わり";
            },
            Duration.ofMinutes(3));
    assertThat(results).containsOnly("終わり");
    MEASUREMENTS.assertWithin("C 登録", CUSTOMERS, TWO_SECONDS);
    MEASUREMENTS.assertWithin("C ログイン", CUSTOMERS, TWO_SECONDS);
  }

  @Test
  @Order(2)
  @DisplayName("通しの負荷: 得意先 50 人と社内 10 人（NFR1.24 から NFR1.30）")
  void wholeLoad() {
    var results =
        Together.run(
            CUSTOMERS + 10,
            person -> {
              if (person < CUSTOMERS) {
                var browser = logIn(person);
                for (var round = 0; round < 4; round++) {
                  customerFlow(browser, person, round);
                }
              } else {
                var browser = staff();
                for (var round = 0; round < 8; round++) {
                  get(browser, "S6 一覧", "/orders");
                  get(browser, "S6 絞り込み", "/orders?status=accepted&deliveryFrom=2026-04-10");
                  get(browser, "S6 氏名", "/orders?q=" + enc("LOAD-届け先 1"));
                  get(browser, "S6 番号", "/orders/O000101");
                  get(browser, "S9 氏名", "/customers?q=" + enc("LOAD-得意先 12"));
                  get(browser, "S4 一覧", "/purchases");
                  get(browser, "S5 入荷", "/receipts");
                }
              }
              return "終わり";
            },
            Duration.ofMinutes(8));
    assertThat(results).containsOnly("終わり");
    MEASUREMENTS.assertWithin("C 暦", 100, THREE_SECONDS);
    MEASUREMENTS.assertWithin("C 確定", 100, TWO_SECONDS);
    MEASUREMENTS.assertWithin("C 花束の一覧", 100, TWO_SECONDS);
    MEASUREMENTS.assertWithin("C 下書きの保存", 100, TWO_SECONDS);
    MEASUREMENTS.assertWithin("C 履歴", 100, TWO_SECONDS);
    MEASUREMENTS.assertWithin("C 完了", 1, TWO_SECONDS);
    MEASUREMENTS.assertWithin("S6", 100, TWO_SECONDS);
    MEASUREMENTS.assertWithin("S9", 100, TWO_SECONDS);
  }

  @Test
  @Order(5)
  @DisplayName("確定の取引の中の平均が 0.1 秒以内で、lock-timeout がない（NFR1.25、NFR7.19）")
  void transactionTimeIsWithinTarget() throws IOException {
    var log = TestLog.read(logDirectory);
    var confirmed = log.events("order.confirmed");
    assertThat(confirmed).isNotEmpty();
    var meanTx =
        confirmed.stream().mapToLong(line -> line.get("txMillis").asLong()).average().orElse(-1);
    assertThat(meanTx).as("取引の中の平均（ミリ秒）").isLessThanOrEqualTo(100.0);
    assertThat(
            log.events("order.rejected").stream()
                .filter(line -> "lock-timeout".equals(line.get("reason").asString())))
        .isEmpty();
  }

  @Test
  @Order(3)
  @DisplayName("一括の削除の 1 回が 0.2 秒以内（NFR1.29）")
  void sweepIsFast() {
    var sweep = app.get(SweepThrottle.class);
    for (var i = 0; i < 30; i++) {
      MEASUREMENTS.measure("一括の削除", () -> sweep.sweepNow("save"));
    }
    MEASUREMENTS.assertWithin("一括の削除", 30, Duration.ofMillis(200));
  }

  @Test
  @Order(4)
  @DisplayName("実行の計画が、全件の読み取りにならない（NFR2.15）")
  void plansUseIndexes() {
    var owner = database.asOwner();
    owner.sql("ANALYZE").update();
    var plans =
        new String[][] {
          {
            "履歴",
            "SELECT * FROM shop_order WHERE customer_id = '"
                + "0".repeat(31)
                + "1' ORDER BY order_number DESC LIMIT 20",
            "shop_order"
          },
          {
            "S6 の状態と届け日",
            "SELECT * FROM shop_order WHERE status = 'accepted' AND delivery_date >= DATE '2026-04-10' ORDER BY order_number LIMIT 50",
            "shop_order"
          },
          {
            "S6 の状態と出荷日",
            "SELECT * FROM shop_order WHERE status = 'accepted' AND ship_date >= DATE '2026-04-10' ORDER BY order_number LIMIT 50",
            "shop_order"
          },
          {
            "メールアドレス",
            "SELECT * FROM customer WHERE email = 'load-1@example.com' AND anonymized_at IS NULL",
            "customer"
          },
          {"注文番号", "SELECT * FROM shop_order WHERE order_number = 'O000101'", "shop_order"},
          {
            "材料",
            "SELECT * FROM shop_order_material WHERE order_number = 'O000101'",
            "shop_order_material"
          },
        };
    // ログインの状態は 500 行と小さく、計画が全件の読み取りを選んでよい。索引があることを確かめる。
    assertThat(
            owner
                .sql(
                    "SELECT count(*) FROM pg_indexes WHERE tablename = 'customer_session'"
                        + " AND indexdef LIKE '%last_used_at%'")
                .query(Integer.class)
                .single())
        .as("期限切れを探す索引（customer_session）")
        .isPositive();
    for (var plan : plans) {
      var text = String.join("\n", owner.sql("EXPLAIN " + plan[1]).query(String.class).list());
      assertThat(text).as(plan[0] + " の計画:\n" + text).doesNotContain("Seq Scan on " + plan[2]);
    }
  }
}
