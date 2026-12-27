package bouquet.performance;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.ordering.Ordering;
import bouquet.shared.database.DatabaseMigration;
import bouquet.stockplanning.StockPlanning;
import bouquet.testing.Staff;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import bouquet.testing.TestLog;
import bouquet.testing.Together;
import bouquet.testing.WebClient;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.aopalliance.intercept.MethodInterceptor;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.beans.factory.config.BeanPostProcessor;
import tools.jackson.databind.JsonNode;

/**
 * 結束と出荷の速さ（NFR1.38 から NFR1.45。Step 32 から 34 の測定のうち、画面の要求の答えまでを測る部分）。
 *
 * <p>規模のデータ（{@link ScaleData}）に、U7 のデータを測定の中で足す（出荷日が今日の受付済みを 200 件に保つ、出荷できず 1,800 件、 出荷日が過ぎて記録のない受注
 * 1,000 件）。結果は build/reports/performance/u7.md。
 */
@Tag("u7")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@DisplayName("結束と出荷の速さ（NFR1.38 から NFR1.45）")
class BundlingPerformance {
  private static final LocalDate TODAY = LocalDate.of(2026, 4, 1);
  private static final Measurements MEASUREMENTS = new Measurements();
  private static final int POOL = 200;

  private static TestDatabase database;
  private static TestApp app;
  private static Path logDirectory;
  private static WebClient staff;
  private static int nextNumber = 60_001;

  @BeforeAll
  static void start() throws IOException {
    logDirectory = Files.createTempDirectory(Path.of("build"), "perf-u7-log");
    database = TestDatabase.durable();
    app =
        TestApp.web(
            database.app(),
            new TestClock("2026-04-01T00:15:00Z"),
            context ->
                context.registerBean(
                    "slowInstruction", BeanPostProcessor.class, () -> new SlowInstructionRead()),
            "bouquet.log-directory=" + logDirectory);
    Staff.createSatoWithPassword(app);
    ScaleData.insert(database.asOwner(), TODAY);
    topUp();
    addCouldNotShip();
    addBundleRows();
    staff = new WebClient(app.port());
    staff.logIn(Staff.SATO, Staff.PASSWORD);
    MEASUREMENTS.note("負荷の平均（始め）: %.2f".formatted(load()));
  }

  @AfterAll
  static void finish() throws IOException {
    MEASUREMENTS.note("負荷の平均（終わり）: %.2f".formatted(load()));
    var log = TestLog.read(logDirectory);
    for (var event :
        List.of(
            "order.bundle-completed",
            "order.ship-completed",
            "order.could-not-ship-completed",
            "order.bundling-instruction-read")) {
      var lines = log.events(event);
      MEASUREMENTS.note(
          "%s の件数 %d、millis の平均 %.1f、95%% %d、最大 %d"
              .formatted(
                  event,
                  lines.size(),
                  mean(lines, "millis"),
                  percentile95(lines, "millis"),
                  lines.stream().mapToLong(line -> line.path("millis").asLong()).max().orElse(0)));
    }
    var bundles = log.events("order.bundle-completed");
    MEASUREMENTS.note(
        "結束の取引の中の時間 txMillis の平均 %.1f、95%% %d"
            .formatted(mean(bundles, "txMillis"), percentile95(bundles, "txMillis")));
    MEASUREMENTS.note(
        "lock-timeout の件数: "
            + log.events("order.bundle-rejected").stream()
                .filter(line -> "lock-timeout".equals(line.path("reason").asString()))
                .count());
    MEASUREMENTS.write(Path.of("build/reports/performance/u7.md"), "U7 の速さの測定", ScaleData.COUNTS);
    app.close();
  }

  private static double load() {
    return ManagementFactory.getOperatingSystemMXBean().getSystemLoadAverage();
  }

  private static double mean(List<JsonNode> lines, String field) {
    return lines.stream().mapToLong(line -> line.path(field).asLong()).average().orElse(-1);
  }

  private static long percentile95(List<JsonNode> lines, String field) {
    var sorted = lines.stream().mapToLong(line -> line.path(field).asLong()).sorted().toArray();
    return sorted.length == 0 ? -1 : sorted[(int) Math.ceil(sorted.length * 0.95) - 1];
  }

  // ---- U7 のデータ ----

  /** 出荷日が今日の受付済みを POOL 件に保つ（足りない分を、材料と使用予定つきで足す）。 */
  private static void topUp() {
    var owner = database.asOwner();
    var have =
        owner
            .sql(
                "SELECT count(*) FROM shop_order WHERE status = 'accepted' AND ship_date = :today::date")
            .param("today", TODAY.toString())
            .query(Integer.class)
            .single();
    var missing = POOL - have;
    if (missing <= 0) {
      return;
    }
    var from = nextNumber;
    var to = nextNumber + missing - 1;
    nextNumber = to + 1;
    owner
        .sql(
            """
            INSERT INTO shop_order
              (order_number, customer_id, submission_key, product_code, product_name, price,
               delivery_date, ship_date, recipient_name, recipient_address, recipient_phone,
               sender_name, message, status, ordered_at, version)
            SELECT 'O' || lpad(n::text, 6, '0'), lpad(to_hex(n % 10000 + 1), 32, '0'),
                   'LOAD-X-' || n, 'LOAD-P' || lpad((n % 45)::text, 3, '0'), 'LOAD-商品 ' || n % 45,
                   3300, :today::date + 1, :today::date, 'LOAD-届け先 ' || n, '東京都千代田区 1-1',
                   '0312345678', 'LOAD-贈り主 ' || n, '規模のデータ', 'accepted', now(), 1
            FROM generate_series(:from, :to) n
            """)
        .param("today", TODAY.toString())
        .param("from", from)
        .param("to", to)
        .update();
    owner
        .sql(
            """
            INSERT INTO shop_order_material (order_number, item_code, quantity)
            SELECT o.order_number, r.item_code, r.quantity
              FROM shop_order o JOIN product_recipe_line r ON r.product_code = o.product_code
             WHERE o.order_number BETWEEN 'O' || lpad(:from::text, 6, '0') AND 'O' || lpad(:to::text, 6, '0')
            """)
        .param("from", from)
        .param("to", to)
        .update();
    owner
        .sql(
            """
            INSERT INTO planned_use (planned_use_id, order_number, item_code, ship_date, quantity)
            SELECT 'LOAD-X-' || order_number || '-' || item_code, order_number, item_code,
                   :today::date, quantity
              FROM shop_order_material
             WHERE order_number BETWEEN 'O' || lpad(:from::text, 6, '0') AND 'O' || lpad(:to::text, 6, '0')
            """)
        .param("today", TODAY.toString())
        .param("from", from)
        .param("to", to)
        .update();
  }

  /**
   * 過去の出荷済みの受注（27,500 件）に、結束の行（受注番号つき）を 1 受注 9 行（材料 3 行 × 入荷分 3 つ）で約 25 万行足す（手順 29 の退き道（a））。
   * 行の数と索引の大きさを実際の規模にするためのもので、入荷分の不変条件には合わせていない（この測定は不変条件を見ない）。
   */
  private static void addBundleRows() {
    var owner = database.asOwner();
    var added =
        owner
            .sql(
                """
                INSERT INTO stock_change
                  (stock_change_id, lot_id, kind, quantity, quantity_before, quantity_after,
                   business_date, order_number, recorded_at)
                SELECT 'LOAD-BO-' || m.order_number || '-' || m.item_code || '-' || k,
                       'LOAD-' || m.item_code || '-' || k, 'bundled', -1, 100, 99, o.ship_date,
                       m.order_number, now()
                  FROM shop_order o
                  JOIN shop_order_material m USING (order_number),
                       generate_series(1, 3) k
                 WHERE o.status = 'shipped' AND o.order_number <= 'O036500'
                """)
            .update();
    owner.sql("ANALYZE").update();
    MEASUREMENTS.note("結束の行（受注番号つき）を足した数: " + added);
  }

  private static final AtomicLong INSTRUCTION_DELAY = new AtomicLong();

  /** 結束指示の読み取り（BundlingReader から呼ばれた計画だけ）を遅らせる。結束の取引の中の呼び出しは遅らせない。本体には何も足さない。 */
  private static final class SlowInstructionRead implements BeanPostProcessor {
    @Override
    public Object postProcessAfterInitialization(Object bean, String beanName) {
      if (!(bean instanceof StockPlanning)) {
        return bean;
      }
      var factory = new ProxyFactory(bean);
      factory.setProxyTargetClass(true);
      factory.addAdvice(
          (MethodInterceptor)
              invocation -> {
                var delay = INSTRUCTION_DELAY.get();
                if (delay > 0
                    && invocation.getMethod().getName().equals("planLotAllocation")
                    && StackWalker.getInstance()
                        .walk(frames ->
                            frames.anyMatch(frame ->
                                frame.getClassName().equals("bouquet.ordering.BundlingReader")))) {
                  Thread.sleep(delay);
                }
                return invocation.proceed();
              });
      return factory.getProxy();
    }
  }

  /** 出荷できず 1,800 件を、出荷できずにした日が 12 か月に散るように足す。 */
  private static void addCouldNotShip() {
    var owner = database.asOwner();
    owner
        .sql(
            """
            INSERT INTO shop_order
              (order_number, customer_id, submission_key, product_code, product_name, price,
               delivery_date, ship_date, recipient_name, recipient_address, recipient_phone,
               sender_name, message, status, ordered_at, could_not_ship_on, version)
            SELECT 'O' || lpad((70000 + n)::text, 6, '0'), lpad(to_hex(n % 10000 + 1), 32, '0'),
                   'LOAD-C-' || n, 'LOAD-P' || lpad((n % 45)::text, 3, '0'), 'LOAD-商品 ' || n % 45,
                   3300, :today::date - n % 360 + 1, :today::date - n % 360, 'LOAD-届け先 ' || n,
                   '東京都千代田区 1-1', '0312345678', 'LOAD-贈り主 ' || n, '規模のデータ',
                   'could-not-ship', now() - interval '1 year', :today::date - n % 360, 1
            FROM generate_series(1, 1800) n
            """)
        .param("today", TODAY.toString())
        .update();
    owner.sql("ANALYZE").update();
  }

  /** 出荷日が過ぎて、出荷も出荷できずも記録のない受注を 1,000 件足す（受付済みと結束済みが半分ずつ）。 */
  private static void addUnrecorded() {
    var owner = database.asOwner();
    owner
        .sql(
            """
            INSERT INTO shop_order
              (order_number, customer_id, submission_key, product_code, product_name, price,
               delivery_date, ship_date, recipient_name, recipient_address, recipient_phone,
               sender_name, message, status, ordered_at, version)
            SELECT 'O' || lpad((80000 + n)::text, 6, '0'), lpad(to_hex(n % 10000 + 1), 32, '0'),
                   'LOAD-U-' || n, 'LOAD-P' || lpad((n % 45)::text, 3, '0'), 'LOAD-商品 ' || n % 45,
                   3300, :today::date - 1 - n % 20, :today::date - 2 - n % 20, 'LOAD-届け先 ' || n,
                   '東京都千代田区 1-1', '0312345678', 'LOAD-贈り主 ' || n, '規模のデータ',
                   CASE WHEN n % 2 = 0 THEN 'accepted' ELSE 'bundled' END, now(), 1
            FROM generate_series(1, 1000) n
            """)
        .param("today", TODAY.toString())
        .update();
    owner.sql("ANALYZE").update();
  }

  private record Target(String number, int version) {
    String text() {
      return number + ":" + version;
    }
  }

  private static List<Target> pick(String status, int count) {
    return database
        .asOwner()
        .sql(
            "SELECT order_number, version FROM shop_order WHERE status = :status"
                + " AND ship_date = :today::date ORDER BY order_number LIMIT :count")
        .param("status", status)
        .param("today", TODAY.toString())
        .param("count", count)
        .query((rs, row) -> new Target(rs.getString(1), rs.getInt(2)))
        .list();
  }

  private static String[] fields(List<Target> targets, String... head) {
    var all = new ArrayList<>(List.of(head));
    targets.forEach(target -> {
      all.add("target");
      all.add(target.text());
    });
    return all.toArray(String[]::new);
  }

  // ---- 測定 ----

  @Test
  @Order(1)
  @DisplayName("結束指示（今日）は 95% 2 秒以内（NFR1.38）")
  void instructionIsFast() throws IOException {
    for (var i = 0; i < 100; i++) {
      var response = MEASUREMENTS.measure("結束指示", () -> staff.get("/bundling"));
      assertThat(response.statusCode()).isEqualTo(200);
    }
    MEASUREMENTS.assertWithin("結束指示", 100, Duration.ofSeconds(2));
    var reads = TestLog.read(logDirectory).events("order.bundling-instruction-read");
    assertThat(mean(reads, "millis")).as("読み取りの中の時間の平均（秒）").isLessThan(300);
    assertThat(percentile95(reads, "millis")).isLessThan(600);
  }

  @Test
  @Order(2)
  @DisplayName(
      "結束は 20 件で、取引の中の時間が平均 0.7 秒、95% 1.1 秒以内、答えまで 95% 1.5 秒以内（NFR1.39）。50 件と 100 件も測る（NFR1.40）")
  void bundlingIsFast() throws IOException {
    for (var n : List.of(1, 20, 50)) {
      var rounds = n <= 20 ? 5 : 3;
      for (var round = 0; round < rounds; round++) {
        topUp();
        var targets = pick("accepted", n);
        assertThat(targets).hasSize(n);
        var response =
            MEASUREMENTS.measure(
                "結束 n=" + n,
                () ->
                    staff.post(
                        "/bundling/bundle",
                        fields(targets, "shipDate", TODAY.toString(), "confirmed", "true")));
        assertThat(response.statusCode())
            .as(response.body().substring(0, Math.min(300, response.body().length())))
            .isEqualTo(303);
        var bundled = pick("bundled", n);
        var shipping =
            MEASUREMENTS.measure(
                "出荷 n=" + n,
                () -> staff.post("/bundling/ship", fields(bundled, "shipDate", TODAY.toString())));
        assertThat(shipping.statusCode()).isEqualTo(303);
      }
    }
    var log = TestLog.read(logDirectory).events("order.bundle-completed");
    for (var n : List.of(1, 20, 50)) {
      var lines = log.stream().filter(line -> line.get("orderCount").asInt() == n).toList();
      MEASUREMENTS.note(
          "結束 n=%d: 件数 %d、txMillis 平均 %.0f 95%% %d、laneWait 最大 %d、waitMillis 95%% %d"
              .formatted(
                  n,
                  lines.size(),
                  mean(lines, "txMillis"),
                  percentile95(lines, "txMillis"),
                  lines.stream()
                      .mapToLong(line -> line.get("laneWaitMillis").asLong())
                      .max()
                      .orElse(0),
                  percentile95(lines, "waitMillis")));
    }
    MEASUREMENTS.assertWithin("結束 n=20", 5, Duration.ofMillis(1500));
    var twenty = log.stream().filter(line -> line.get("orderCount").asInt() == 20).toList();
    assertThat(mean(twenty, "txMillis")).as("n=20 の txMillis の平均").isLessThanOrEqualTo(700);
    assertThat(percentile95(twenty, "txMillis"))
        .as("n=20 の txMillis の 95%")
        .isLessThanOrEqualTo(1100);
    MEASUREMENTS.assertWithin("出荷 n=", 3, Duration.ofSeconds(2));
  }

  @Test
  @Order(3)
  @DisplayName("出荷できず（1 件）は 95% 2 秒以内。月ごとの件数と月の一覧と出荷の画面は 95% 2 秒以内（NFR1.43、NFR1.44、NFR1.42）")
  void couldNotShipAndCountsAreFast() throws IOException {
    topUp();
    for (var target : pick("accepted", 20)) {
      var response =
          MEASUREMENTS.measure(
              "出荷できず",
              () ->
                  staff.post(
                      "/bundling/could-not-ship/" + target.number(),
                      "version",
                      String.valueOf(target.version())));
      assertThat(response.statusCode()).isEqualTo(303);
    }
    for (var i = 0; i < 100; i++) {
      assertThat(
              MEASUREMENTS
                  .measure("月ごとの件数", () -> staff.get("/bundling/could-not-ship-counts"))
                  .statusCode())
          .isEqualTo(200);
      var month = TODAY.minusMonths(i % 12).toString().substring(0, 7);
      assertThat(
              MEASUREMENTS
                  .measure("月の一覧", () -> staff.get("/bundling/could-not-ship-counts/" + month))
                  .statusCode())
          .isEqualTo(200);
      assertThat(MEASUREMENTS.measure("出荷の画面", () -> staff.get("/bundling/shipping")).statusCode())
          .isEqualTo(200);
    }
    MEASUREMENTS.assertWithin("出荷できず", 20, Duration.ofSeconds(2));
    MEASUREMENTS.assertWithin("月ごとの件数", 100, Duration.ofSeconds(2));
    MEASUREMENTS.assertWithin("月の一覧", 100, Duration.ofSeconds(2));
    MEASUREMENTS.assertWithin("出荷の画面", 100, Duration.ofSeconds(2));
    var lines = TestLog.read(logDirectory).events("order.could-not-ship-completed");
    MEASUREMENTS.note(
        "出荷できず 取引の millis 平均 %.0f、95%% %d"
            .formatted(mean(lines, "millis"), percentile95(lines, "millis")));
  }

  @Test
  @Order(5)
  @DisplayName("実行の計画: 出荷できずの月ごとの数えと一覧、結束の行の読み取りが、V7 の索引を使い、全件の読み取りにならない（NFR2.24、NFR2.25）")
  void plansUseTheIndexes() {
    var owner = database.asOwner();
    var countsPlan =
        plan(
            owner,
            "SELECT to_char(could_not_ship_on, 'YYYY-MM'), count(*) FROM shop_order"
                + " WHERE status = 'could-not-ship' AND could_not_ship_on >= DATE '2025-04-01'"
                + " AND could_not_ship_on < DATE '2026-05-01' GROUP BY 1");
    assertThat(countsPlan).contains("shop_order_could_not_ship_idx");
    var listPlan =
        plan(
            owner,
            "SELECT * FROM shop_order WHERE status = 'could-not-ship'"
                + " AND could_not_ship_on >= DATE '2026-03-01' AND could_not_ship_on < DATE '2026-04-01'"
                + " ORDER BY could_not_ship_on, order_number");
    assertThat(listPlan).contains("shop_order_could_not_ship_idx");
    assertThat(plan(owner, "SELECT * FROM stock_change WHERE order_number = 'O000001'"))
        .contains("stock_change_order_idx");
    // 結束の取引が入荷分を読む文（readRemainingLots）と同じ条件。残りがある入荷分の部分索引（V1 の
    // stock_lot_remaining_idx、V3 の stock_lot_arrival_remaining_idx のどちらか）を使う。
    var lotPlan =
        plan(
            owner,
            "SELECT * FROM stock_lot WHERE remaining_quantity > 0"
                + " AND item_code IN ('LOAD-001', 'LOAD-002', 'LOAD-003')");
    assertThat(lotPlan).contains("remaining_idx").doesNotContain("Seq Scan");
    assertThat(
            plan(
                owner,
                "SELECT count(*) FROM shop_order WHERE status IN ('accepted', 'bundled')"
                    + " AND ship_date < DATE '2026-04-01'"))
        .contains("shop_order_status_ship_idx");
  }

  private static String plan(org.springframework.jdbc.core.simple.JdbcClient owner, String sql) {
    owner.sql("SET enable_seqscan = off").update();
    try {
      return String.join("\n", owner.sql("EXPLAIN " + sql).query(String.class).list());
    } finally {
      owner.sql("RESET enable_seqscan").update();
    }
  }

  @Test
  @Order(4)
  @DisplayName("S2 の表示は、出荷の記録がない受注を 1,000 件足しても、95% 2 秒以内で、todo.source-failed が出ない（NFR1.45）")
  void todayIsFast() throws IOException {
    addUnrecorded();
    for (var i = 0; i < 100; i++) {
      var response = MEASUREMENTS.measure("S2 の表示", () -> staff.get("/today"));
      assertThat(response.statusCode()).isEqualTo(200);
    }
    MEASUREMENTS.assertWithin("S2 の表示", 100, Duration.ofSeconds(2));
    assertThat(TestLog.read(logDirectory).events("todo.source-failed")).isEmpty();
  }

  // ---- 手順 3、7、33、34、35（手順 29 の退き道（a）で、U7 のデータをこの測定の中に足して測る）----

  private static List<JsonNode> since(String event, int skip) throws IOException {
    var all = TestLog.read(logDirectory).events(event);
    return all.subList(Math.min(skip, all.size()), all.size());
  }

  private static int logCount(String event) throws IOException {
    return TestLog.read(logDirectory).events(event).size();
  }

  private static long lockTimeouts(int skip) throws IOException {
    return since("order.", skip).stream()
        .filter(line -> "lock-timeout".equals(line.path("reason").asString()))
        .count();
  }

  private static void sleep(long millis) {
    try {
      Thread.sleep(millis);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }

  private static WebClient newStaff() {
    var browser = new WebClient(app.port());
    assertThat(browser.logIn(Staff.SATO, Staff.PASSWORD).statusCode()).isIn(302, 303);
    // 送るための印を持つ画面を 1 度開いておく。
    assertThat(browser.get("/bundling").statusCode()).isEqualTo(200);
    return browser;
  }

  private static int versionOf(String number) {
    return database
        .asOwner()
        .sql("SELECT version FROM shop_order WHERE order_number = :n")
        .param("n", number)
        .query(Integer.class)
        .single();
  }

  private static LocalDate deliveryOf(String number) {
    return database
        .asOwner()
        .sql("SELECT delivery_date FROM shop_order WHERE order_number = :n")
        .param("n", number)
        .query(LocalDate.class)
        .single();
  }

  @Test
  @Order(0)
  @DisplayName("V7 を規模のデータの上で上げる時間（手順 3、NFR14.10。索引の作成は数秒の見積もり）")
  void upgradeOnScaleData() {
    var owner = database.asOwner();
    MEASUREMENTS.note(
        "V7 を上げる前の stock_change %d 行（うち受注番号つき %d 行）、shop_order %d 行、shop_order（出荷できず）%d 行"
            .formatted(
                owner.sql("SELECT count(*) FROM stock_change").query(Integer.class).single(),
                owner
                    .sql("SELECT count(*) FROM stock_change WHERE order_number IS NOT NULL")
                    .query(Integer.class)
                    .single(),
                owner.sql("SELECT count(*) FROM shop_order").query(Integer.class).single(),
                owner
                    .sql("SELECT count(*) FROM shop_order WHERE status = 'could-not-ship'")
                    .query(Integer.class)
                    .single()));
    var longest = 0L;
    for (var run = 1; run <= 3; run++) {
      // 完全に戻す（索引を落とし、版 7 の行を消す）手順と同じ状態から、アプリの上げる道具で上げる。
      owner.sql("DROP INDEX shop_order_could_not_ship_idx").update();
      owner.sql("DROP INDEX stock_change_order_idx").update();
      owner.sql("DELETE FROM flyway_schema_history WHERE version = '7'").update();
      var started = System.nanoTime();
      var applied =
          new DatabaseMigration(
                  database.ownerDataSource(), bouquet.testing.TestDatabase.BACKUP_PASSWORD)
              .migrate();
      var taken = Duration.ofNanos(System.nanoTime() - started).toMillis();
      assertThat(applied).isEqualTo(1);
      assertThat(
              owner
                  .sql(
                      "SELECT count(*) FROM pg_index WHERE indisvalid AND indexrelid IN"
                          + " (to_regclass('shop_order_could_not_ship_idx'),"
                          + " to_regclass('stock_change_order_idx'))")
                  .query(Integer.class)
                  .single())
          .isEqualTo(2);
      MEASUREMENTS.note("V7 を上げる時間 %d 回目: %d ms（負荷の平均 %.2f）".formatted(run, taken, load()));
      longest = Math.max(longest, taken);
    }
    owner.sql("ANALYZE").update();
    // 見積もりは「数秒」。10 秒を超えたら知らせる。
    assertThat(longest).as("V7 を上げる時間の最大（ms）").isLessThanOrEqualTo(10_000L);
  }

  @Test
  @Order(6)
  @DisplayName("出荷は 100 件（1 区切りの上限）でも、答えまで 95% 2 秒以内、取引の中は 95% 1.3 秒以内（NFR1.42）")
  void shippingOneHundredIsFast() throws IOException {
    var skip = logCount("order.ship-completed");
    for (var round = 0; round < 3; round++) {
      topUp();
      for (var half = 0; half < 2; half++) {
        var targets = pick("accepted", 50);
        assertThat(targets).hasSize(50);
        assertThat(
                staff
                    .post(
                        "/bundling/bundle",
                        fields(targets, "shipDate", TODAY.toString(), "confirmed", "true"))
                    .statusCode())
            .isEqualTo(303);
      }
      var bundled = pick("bundled", 100);
      assertThat(bundled).hasSize(100);
      var response =
          MEASUREMENTS.measure(
              "出荷 n=100",
              () -> staff.post("/bundling/ship", fields(bundled, "shipDate", TODAY.toString())));
      assertThat(response.statusCode()).isEqualTo(303);
    }
    MEASUREMENTS.assertWithin("出荷 n=100", 3, Duration.ofSeconds(2));
    var lines =
        since("order.ship-completed", skip).stream()
            .filter(line -> line.path("orderCount").asInt() == 100)
            .toList();
    MEASUREMENTS.note(
        "出荷 n=100: 件数 %d、txMillis 平均 %.0f 95%% %d 最大 %d"
            .formatted(
                lines.size(),
                mean(lines, "txMillis"),
                percentile95(lines, "txMillis"),
                lines.stream().mapToLong(line -> line.path("txMillis").asLong()).max().orElse(0)));
    assertThat(lines).hasSize(3);
    assertThat(percentile95(lines, "txMillis")).isLessThanOrEqualTo(1_300);
  }

  /** 出荷日が今日の受付済み（POOL 件）を、番号を指定して脇へ寄せる、または戻す。 */
  private static void moveAside(List<String> numbers, int days) {
    if (numbers.isEmpty()) {
      return;
    }
    var owner = database.asOwner();
    owner
        .sql(
            "UPDATE shop_order SET ship_date = ship_date + :days, delivery_date = delivery_date + :days"
                + " WHERE order_number IN (:numbers)")
        .param("days", days)
        .param("numbers", numbers)
        .update();
    owner
        .sql(
            "UPDATE planned_use SET ship_date = ship_date + :days WHERE order_number IN (:numbers)")
        .param("days", days)
        .param("numbers", numbers)
        .update();
  }

  private static void addOrdersWithItems(int from, int count, int items) {
    var owner = database.asOwner();
    var to = from + count - 1;
    owner
        .sql(
            """
            INSERT INTO shop_order
              (order_number, customer_id, submission_key, product_code, product_name, price,
               delivery_date, ship_date, recipient_name, recipient_address, recipient_phone,
               sender_name, message, status, ordered_at, version)
            SELECT 'O' || lpad(n::text, 6, '0'), lpad(to_hex(n % 10000 + 1), 32, '0'),
                   'LOAD-K7-' || n, 'LOAD-P000', 'LOAD-商品 0', 3300, :today::date + 1, :today::date,
                   'LOAD-届け先 ' || n, '東京都千代田区 1-1', '0312345678', 'LOAD-贈り主 ' || n,
                   '規模のデータ', 'accepted', now(), 1
            FROM generate_series(:from, :to) n
            """)
        .param("today", TODAY.toString())
        .param("from", from)
        .param("to", to)
        .update();
    owner
        .sql(
            """
            INSERT INTO shop_order_material (order_number, item_code, quantity)
            SELECT o.order_number, 'LOAD-' || lpad(i::text, 3, '0'), 1
              FROM shop_order o, generate_series(0, :last) i
             WHERE o.order_number BETWEEN 'O' || lpad(:from::text, 6, '0') AND 'O' || lpad(:to::text, 6, '0')
            """)
        .param("last", items - 1)
        .param("from", from)
        .param("to", to)
        .update();
    owner
        .sql(
            """
            INSERT INTO planned_use (planned_use_id, order_number, item_code, ship_date, quantity)
            SELECT 'LOAD-K7-' || order_number || '-' || item_code, order_number, item_code,
                   :today::date, quantity
              FROM shop_order_material
             WHERE order_number BETWEEN 'O' || lpad(:from::text, 6, '0') AND 'O' || lpad(:to::text, 6, '0')
            """)
        .param("today", TODAY.toString())
        .param("from", from)
        .param("to", to)
        .update();
  }

  @Test
  @Order(7)
  @DisplayName("押さえる単品が 1 種、10 種、100 種のときの、結束の取引の時間（NFR2.26、NFR1.40）")
  void lockedItemCountsAreMeasured() throws IOException {
    var aside =
        database
            .asOwner()
            .sql(
                "SELECT order_number FROM shop_order WHERE status = 'accepted'"
                    + " AND ship_date = :today::date ORDER BY order_number")
            .param("today", TODAY.toString())
            .query(String.class)
            .list();
    var skip = logCount("order.bundle-completed");
    var shipSkip = logCount("order.ship-completed");
    moveAside(aside, 40);
    try {
      for (var items : List.of(1, 10, 100)) {
        for (var round = 0; round < 3; round++) {
          var from = nextNumber;
          nextNumber += 10;
          addOrdersWithItems(from, 10, items);
          var targets = pick("accepted", 10);
          assertThat(targets).hasSize(10);
          var response =
              MEASUREMENTS.measure(
                  "結束 単品 " + items + " 種",
                  () ->
                      staff.post(
                          "/bundling/bundle",
                          fields(targets, "shipDate", TODAY.toString(), "confirmed", "true")));
          assertThat(response.statusCode())
              .as(response.body().substring(0, Math.min(300, response.body().length())))
              .isEqualTo(303);
          var bundled = pick("bundled", 10);
          assertThat(
                  staff
                      .post("/bundling/ship", fields(bundled, "shipDate", TODAY.toString()))
                      .statusCode())
              .isEqualTo(303);
        }
      }
    } finally {
      moveAside(aside, -40);
    }
    var lines = since("order.bundle-completed", skip);
    for (var items : List.of(1, 10, 100)) {
      var some =
          lines.stream().filter(line -> line.path("lockedItemCount").asInt() == items).toList();
      MEASUREMENTS.note(
          "押さえた単品 %d 種（受注 10 件）: 件数 %d、txMillis 平均 %.0f 95%% %d 最大 %d、答えまで（結束 単品 %d 種）"
              .formatted(
                  items,
                  some.size(),
                  mean(some, "txMillis"),
                  percentile95(some, "txMillis"),
                  some.stream().mapToLong(line -> line.path("txMillis").asLong()).max().orElse(0),
                  items));
      assertThat(some).as("単品 %d 種を押さえた結束".formatted(items)).hasSize(3);
      // NFR2.26 は、押さえる行の数と時間を測って記録することを求める（時間の基準はない）。
      // 取引の基準（NFR1.40 の 1.5 秒）は、1 受注 3 行ほどの受注の 20 件と 50 件で見る。
      // 100 種では 10 件で 1,000 行の材料になり、実際の受注（1 受注 3 行ほど）の 10 倍から 30 倍なので、記録だけにする。
      if (items <= 10) {
        assertThat(percentile95(some, "txMillis")).isLessThanOrEqualTo(1_500);
      }
    }
    MEASUREMENTS.assertWithin("結束 単品 1 種", 3, Duration.ofMillis(1_500));
    MEASUREMENTS.assertWithin("結束 単品 10 種", 3, Duration.ofMillis(1_500));
    assertThat(since("order.ship-completed", shipSkip)).hasSize(9);
  }

  @Test
  @Order(8)
  @DisplayName("結束の列の待ち: 4 人が同時に 20 件ずつ結束しても、列の待ちは 5 秒を超えず、lock-timeout は 0 件（NFR7.35）")
  void bundlingLaneWaitIsShort() throws IOException {
    var browsers = List.of(newStaff(), newStaff(), newStaff(), newStaff());
    var skip = logCount("order.bundle-completed");
    var allSkip = logCount("order.");
    for (var round = 0; round < 3; round++) {
      topUp();
      var all = pick("accepted", 80);
      assertThat(all).hasSize(80);
      var results =
          Together.run(
              4,
              person ->
                  MEASUREMENTS
                      .measure(
                          "結束 4 人同時 n=20",
                          () ->
                              browsers
                                  .get(person)
                                  .post(
                                      "/bundling/bundle",
                                      fields(
                                          all.subList(person * 20, person * 20 + 20),
                                          "shipDate",
                                          TODAY.toString(),
                                          "confirmed",
                                          "true")))
                      .statusCode(),
              Duration.ofMinutes(2));
      assertThat(results).containsOnly(303);
      var bundled = pick("bundled", 100);
      assertThat(
              staff
                  .post("/bundling/ship", fields(bundled, "shipDate", TODAY.toString()))
                  .statusCode())
          .isEqualTo(303);
    }
    var lines = since("order.bundle-completed", skip);
    var lane = lines.stream().mapToLong(line -> line.path("laneWaitMillis").asLong()).max();
    MEASUREMENTS.note(
        "4 人同時の結束（20 件）: 件数 %d、laneWaitMillis の 95%% %d 最大 %d、waitMillis の 95%% %d 最大 %d、lock-timeout %d 件"
            .formatted(
                lines.size(),
                percentile95(lines, "laneWaitMillis"),
                lane.orElse(0),
                percentile95(lines, "waitMillis"),
                lines.stream().mapToLong(line -> line.path("waitMillis").asLong()).max().orElse(0),
                lockTimeouts(allSkip)));
    assertThat(lines).hasSize(12);
    assertThat(lane.orElse(0)).isLessThanOrEqualTo(5_000L);
    assertThat(lockTimeouts(allSkip)).isZero();
  }

  @Test
  @Order(9)
  @DisplayName("S2 の 2 つの読み込みは、それぞれ 0.3 秒以内（NFR1.45。1 つずつと、2 つ同時の両方）")
  void shipmentSummaryReadsAreShort() {
    var ordering = app.get(Ordering.class);
    for (var i = 0; i < 30; i++) {
      // 2 秒の覚えが切れてから読む（切れないと、覚えを返すだけの時間を測ってしまう）。
      sleep(2_100);
      MEASUREMENTS.measure("S2 の読み込み（1 つ）", ordering::readShipmentSummary);
    }
    for (var i = 0; i < 10; i++) {
      sleep(2_100);
      Together.run(
          2, person -> MEASUREMENTS.measure("S2 の読み込み（2 つ同時）", ordering::readShipmentSummary));
    }
    MEASUREMENTS.assertWithin("S2 の読み込み（1 つ）", 30, Duration.ofMillis(300));
    MEASUREMENTS.assertWithin("S2 の読み込み（2 つ同時）", 20, Duration.ofMillis(300));
  }

  @Test
  @Order(10)
  @DisplayName("結束指示の読み取りを 2 秒遅らせても、結束の取引の中の時間の増えは 0.1 秒以下（NFR1.41、NFR7.32）")
  void slowInstructionReadsDoNotSlowBundling() throws IOException {
    var readers = List.of(newStaff(), newStaff(), newStaff());
    var bundler = newStaff();
    var quietMeans = new ArrayList<Double>();
    var delayedMeans = new ArrayList<Double>();
    // 遅れなしと遅れありを 1 回ずつ交互に動かす（後の回ほど遅くなる偏りを避ける）。
    for (var round = 0; round < 5; round++) {
      for (var delay : List.of(0L, 2_000L)) {
        INSTRUCTION_DELAY.set(delay);
        try {
          topUp();
          var skip = logCount("order.bundle-completed");
          var targets = pick("accepted", 20);
          assertThat(targets).hasSize(20);
          Together.run(
              4,
              person -> {
                if (person == 0) {
                  // 読み取りが門の席と接続を持って遅れている間に結束する。
                  sleep(600);
                  return bundler
                      .post(
                          "/bundling/bundle",
                          fields(targets, "shipDate", TODAY.toString(), "confirmed", "true"))
                      .statusCode();
                }
                return readers.get(person - 1).get("/bundling").statusCode();
              },
              Duration.ofMinutes(2));
          var lines = since("order.bundle-completed", skip);
          assertThat(lines).hasSize(1);
          (delay == 0 ? quietMeans : delayedMeans).add(mean(lines, "txMillis"));
          var bundled = pick("bundled", 20);
          staff.post("/bundling/ship", fields(bundled, "shipDate", TODAY.toString()));
        } finally {
          INSTRUCTION_DELAY.set(0);
        }
      }
    }
    var quiet = quietMeans.stream().mapToDouble(Double::doubleValue).average().orElse(0);
    var delayed = delayedMeans.stream().mapToDouble(Double::doubleValue).average().orElse(0);
    MEASUREMENTS.note(
        "結束指示の読み取りを 2 秒遅らせたとき: 結束（20 件）の txMillis の平均 遅れなし %.0f ms（%s）、遅れあり %.0f ms（%s）、差 %.0f ms"
            .formatted(quiet, quietMeans, delayed, delayedMeans, delayed - quiet));
    assertThat(delayed - quiet).as("取引の中の時間の増え（ms）").isLessThanOrEqualTo(100.0);
  }

  @Test
  @Order(11)
  @DisplayName("結束の最中の U6 の変更の答えは、結束の取引の残り + 自分の処理に収まる（20 件で 1.4 秒、50 件で 1.8 秒。NFR1.41）")
  void changesDuringBundlingFitTheTransaction() throws IOException {
    var changeable =
        database
            .asOwner()
            .sql(
                "SELECT order_number FROM shop_order WHERE status = 'accepted'"
                    + " AND delivery_date BETWEEN DATE '2026-04-11' AND DATE '2026-06-20'"
                    + " AND order_number <= 'O036500' ORDER BY order_number")
            .query(String.class)
            .list();
    assertThat(changeable).hasSizeGreaterThan(200);
    var next = new AtomicInteger(5_000);
    var bundler = newStaff();
    var changers = List.of(newStaff(), newStaff(), newStaff());
    var skip = logCount("order.");
    for (var n : List.of(20, 50)) {
      for (var round = 0; round < 5; round++) {
        topUp();
        var targets = pick("accepted", n);
        assertThat(targets).hasSize(n);
        var results =
            Together.run(
                4,
                person -> {
                  if (person == 0) {
                    return bundler
                        .post(
                            "/bundling/bundle",
                            fields(targets, "shipDate", TODAY.toString(), "confirmed", "true"))
                        .statusCode();
                  }
                  var browser = changers.get(person - 1);
                  var number = changeable.get(next.getAndIncrement() % changeable.size());
                  browser.get("/orders/" + number);
                  var version = versionOf(number);
                  var date = deliveryOf(number).plusDays(1);
                  // 結束の取引が単品を押さえている間に、変更が着くようにそろえる。
                  sleep(250);
                  return MEASUREMENTS
                      .measure(
                          "変更（結束 n=" + n + " の最中）",
                          () ->
                              browser.post(
                                  "/orders/" + number + "/delivery",
                                  "newDate",
                                  date.toString(),
                                  "version",
                                  String.valueOf(version)))
                      .statusCode();
                },
                Duration.ofMinutes(2));
        assertThat(results.getFirst()).isEqualTo(303);
        assertThat(results.stream().skip(1))
            .allSatisfy(code -> assertThat((Integer) code).isLessThan(500));
        var bundled = pick("bundled", n);
        staff.post("/bundling/ship", fields(bundled, "shipDate", TODAY.toString()));
      }
    }
    var changed = since("order.delivery-changed", 0);
    MEASUREMENTS.note(
        "結束の最中の変更: order.delivery-changed %d 件、waitMillis の 95%% %d 最大 %d、lock-timeout %d 件"
            .formatted(
                changed.size(),
                percentile95(changed, "waitMillis"),
                changed.stream()
                    .mapToLong(line -> line.path("waitMillis").asLong())
                    .max()
                    .orElse(0),
                lockTimeouts(skip)));
    MEASUREMENTS.assertWithin("変更（結束 n=20 の最中）", 15, Duration.ofMillis(1_400));
    MEASUREMENTS.assertWithin("変更（結束 n=50 の最中）", 15, Duration.ofMillis(1_800));
    assertThat(lockTimeouts(skip)).isZero();
  }
}
