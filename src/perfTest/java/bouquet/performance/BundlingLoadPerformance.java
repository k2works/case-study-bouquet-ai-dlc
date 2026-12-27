package bouquet.performance;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.purchasing.NewPurchase;
import bouquet.purchasing.Purchasing;
import bouquet.shared.Actor;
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
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;
import java.util.regex.Pattern;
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
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import tools.jackson.databind.JsonNode;

/**
 * 結束と出荷の、得意先と同時の負荷（NFR1.46、NFR7.35、NFR7.36、NFR7.40。Step 32 と 36）。
 *
 * <p>{@link BundlingPerformance} と同じ規模のデータの上で、暦の門を埋める得意先と、確定専用の門を埋める得意先、社内 10 人の操作を重ねる。 結果は
 * build/reports/performance/u7-load.md。U7 のデータは手順 29 の退き道（a）で、この測定の中で足す。
 */
@Tag("u7")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@DisplayName("結束と出荷の負荷（NFR1.46、NFR7.35、NFR7.36、NFR7.40）")
class BundlingLoadPerformance {
  private static final LocalDate TODAY = LocalDate.of(2026, 4, 1);
  private static Measurements MEASUREMENTS = new Measurements();
  private static final int POOL = 200;
  private static final Actor SATO = Actor.staff(Staff.SATO, true);
  private static final Pattern SUBMISSION_KEY =
      Pattern.compile("name=\"submissionKey\"[^>]*value=\"([^\"]+)\"");
  private static final AtomicInteger NEXT_KEY = new AtomicInteger(7_000_000);
  private static final AtomicInteger NEXT_FUTURE = new AtomicInteger(3_000);
  private static final AtomicInteger CONFIRMED = new AtomicInteger();
  private static final ConcurrentLinkedQueue<Long> READ_GATE_WAITS = new ConcurrentLinkedQueue<>();

  private static TestDatabase database;
  private static TestApp app;
  private static Path logDirectory;
  private static int nextNumber = 60_001;
  private static List<String> future;

  @BeforeAll
  static void start() throws IOException {
    logDirectory = Files.createTempDirectory(Path.of("build"), "perf-u7-load-log");
    database = TestDatabase.durable();
    app =
        TestApp.web(
            database.app(),
            new TestClock("2026-04-01T00:15:00Z"),
            context ->
                context.registerBean(
                    "readGateWaits", BeanPostProcessor.class, () -> new ReadGateWaits()),
            "bouquet.log-directory=" + logDirectory,
            "bouquet.ledger.directory="
                + Files.createTempDirectory(Path.of("build"), "perf-u8l-ledger"),
            "bouquet.backup.directory="
                + Files.createTempDirectory(Path.of("build"), "perf-u8l-backups"));
    Staff.createSatoWithPassword(app);
    ScaleData.insert(database.asOwner(), TODAY);
    ensurePool();
    addCouldNotShip();
    future =
        database
            .asOwner()
            .sql(
                "SELECT order_number FROM shop_order WHERE status = 'accepted'"
                    + " AND delivery_date BETWEEN DATE '2026-04-11' AND DATE '2026-06-20'"
                    + " AND order_number <= 'O036500' ORDER BY order_number")
            .query(String.class)
            .list();
    assertThat(future).hasSizeGreaterThan(500);
    MEASUREMENTS.note("負荷の平均（始め）: %.2f".formatted(load()));
  }

  @AfterAll
  static void finish() throws IOException {
    MEASUREMENTS.note("負荷の平均（終わり）: %.2f".formatted(load()));
    MEASUREMENTS.write(
        Path.of("build/reports/performance/u7-load-end.md"), "U7 の負荷の測定（終わり）", ScaleData.COUNTS);
    app.close();
  }

  private static double load() {
    return ManagementFactory.getOperatingSystemMXBean().getSystemLoadAverage();
  }

  /** 社内の読み取りの門（StaffReadGate）の、席を待った時間を測る。本体には何も足さず、起動のときにテストが部品を包む。 */
  private static final class ReadGateWaits implements BeanPostProcessor {
    @Override
    @SuppressWarnings("unchecked")
    public Object postProcessAfterInitialization(Object bean, String beanName) {
      if (!bean.getClass().getSimpleName().equals("StaffReadGate")) {
        return bean;
      }
      var factory = new ProxyFactory(bean);
      factory.setProxyTargetClass(true);
      factory.addAdvice(
          (MethodInterceptor)
              invocation -> {
                if (!invocation.getMethod().getName().equals("run")) {
                  return invocation.proceed();
                }
                var queuedAt = System.nanoTime();
                var original = (Supplier<Object>) invocation.getArguments()[0];
                invocation.getArguments()[0] =
                    (Supplier<Object>)
                        () -> {
                          READ_GATE_WAITS.add(System.nanoTime() - queuedAt);
                          return original.get();
                        };
                return invocation.proceed();
              });
      return factory.getProxy();
    }
  }

  // ---- 記録の読み取り ----

  private static int count(String event) throws IOException {
    return TestLog.read(logDirectory).events(event).size();
  }

  private static List<JsonNode> since(String event, int skip) throws IOException {
    var all = TestLog.read(logDirectory).events(event);
    return all.subList(Math.min(skip, all.size()), all.size());
  }

  private static long percentile95(List<JsonNode> lines, String field) {
    var sorted = lines.stream().mapToLong(line -> line.path(field).asLong()).sorted().toArray();
    return sorted.length == 0 ? -1 : sorted[(int) Math.ceil(sorted.length * 0.95) - 1];
  }

  private static long maximum(List<JsonNode> lines, String field) {
    return lines.stream().mapToLong(line -> line.path(field).asLong()).max().orElse(-1);
  }

  private static long lockTimeouts(int skip) throws IOException {
    return since("", skip).stream()
        .filter(line -> "lock-timeout".equals(line.path("reason").asString()))
        .count();
  }

  /** lock-timeout の内訳（出来事の名前と原因ごとの件数）。 */
  private static String lockTimeoutKinds(int skip) throws IOException {
    var kinds = new java.util.TreeMap<String, Integer>();
    for (var line : since("", skip)) {
      if ("lock-timeout".equals(line.path("reason").asString())) {
        kinds.merge(
            line.path("event").asString() + "/" + line.path("cause").asString(), 1, Integer::sum);
      }
    }
    return kinds.toString();
  }

  private static String readGateNote(int from) {
    var all = READ_GATE_WAITS.stream().skip(from).sorted().toList();
    if (all.isEmpty()) {
      return "StaffReadGate の席の待ち: 記録なし";
    }
    var p95 = all.get((int) Math.ceil(all.size() * 0.95) - 1);
    return "StaffReadGate の席の待ち: %d 回、95%% %d ms、最大 %d ms"
        .formatted(all.size(), p95 / 1_000_000, all.getLast() / 1_000_000);
  }

  private static long readGateP95Millis(int from) {
    var all = READ_GATE_WAITS.stream().skip(from).sorted().toList();
    return all.isEmpty() ? -1 : all.get((int) Math.ceil(all.size() * 0.95) - 1) / 1_000_000;
  }

  // ---- データ ----

  /** 出荷日が今日の受付済みが POOL 件を下回ったら、材料と使用予定つきで足して POOL 件に戻す。 */
  private static synchronized void ensurePool() {
    var owner = database.asOwner();
    var have =
        owner
            .sql(
                "SELECT count(*) FROM shop_order WHERE status = 'accepted' AND ship_date = :today::date")
            .param("today", TODAY.toString())
            .query(Integer.class)
            .single();
    if (have >= 60) {
      return;
    }
    var from = nextNumber;
    var to = nextNumber + (POOL - have) - 1;
    nextNumber = to + 1;
    // 受注、材料、使用予定を 1 つの文で足す（途中で失敗しても半端に残さない）。単品の押さえと
    // 取り合って「デッドロック」になったときは、同じ文をやり直す（足す側の都合で、アプリの失敗ではない）。
    for (var attempt = 1; ; attempt++) {
      try {
        inItemOrder(client ->
            client
                .sql(
                    """
                    WITH o AS (
                      INSERT INTO shop_order
                        (order_number, customer_id, submission_key, product_code, product_name, price,
                         delivery_date, ship_date, recipient_name, recipient_address, recipient_phone,
                         sender_name, message, status, ordered_at, version)
                      SELECT 'O' || lpad(n::text, 6, '0'), lpad(to_hex(9000 + n % 900), 32, '0'),
                             'LOAD-X-' || n, 'LOAD-P' || lpad((n % 45)::text, 3, '0'),
                             'LOAD-商品 ' || n % 45, 3300, :today::date + 1, :today::date,
                             'LOAD-届け先 ' || n, '東京都千代田区 1-1', '0312345678', 'LOAD-贈り主 ' || n,
                             '規模のデータ', 'accepted', now(), 1
                      FROM generate_series(:from, :to) n
                      RETURNING order_number, product_code
                    ), m AS (
                      INSERT INTO shop_order_material (order_number, item_code, quantity)
                      SELECT o.order_number, r.item_code, r.quantity
                        FROM o JOIN product_recipe_line r ON r.product_code = o.product_code
                      RETURNING order_number, item_code, quantity
                    )
                    INSERT INTO planned_use (planned_use_id, order_number, item_code, ship_date, quantity)
                    SELECT 'LOAD-X-' || order_number || '-' || item_code, order_number, item_code,
                           :today::date, quantity
                      FROM m
                    """)
                .param("today", TODAY.toString())
                .param("from", from)
                .param("to", to)
                .update());
        return;
      } catch (org.springframework.dao.PessimisticLockingFailureException e) {
        if (attempt >= 20) {
          throw e;
        }
        pause(100);
      }
    }
  }

  /**
   * 単品をコードの順に（アプリの結束、確定と同じ順で）押さえてから、1 つの取引で足す。足す側が単品を好きな順に
   * 押さえると、アプリの取引と取り合ってデッドロックになるため（測定の道具の都合で、アプリの失敗ではない）。
   */
  private static void inItemOrder(java.util.function.Consumer<JdbcClient> work) {
    try (var connection = database.ownerDataSource().getConnection()) {
      connection.setAutoCommit(false);
      try {
        var client = JdbcClient.create(new SingleConnectionDataSource(connection, true));
        client.sql("SELECT item_code FROM item ORDER BY item_code FOR KEY SHARE").query().rowSet();
        work.accept(client);
        connection.commit();
      } catch (RuntimeException e) {
        connection.rollback();
        throw e;
      }
    } catch (java.sql.SQLException e) {
      throw new IllegalStateException(e);
    }
  }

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

  private record Target(String number, int version) {
    String text() {
      return number + ":" + version;
    }
  }

  private static List<Target> pick(String status, int count, int offset) {
    return database
        .asOwner()
        .sql(
            "SELECT order_number, version FROM shop_order WHERE status = :status"
                + " AND ship_date = :today::date ORDER BY order_number LIMIT :count OFFSET :offset")
        .param("status", status)
        .param("today", TODAY.toString())
        .param("count", count)
        .param("offset", offset)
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

  private static String nextFuture() {
    return future.get(NEXT_FUTURE.getAndIncrement() % future.size());
  }

  private static List<String> orderable() {
    return database
        .asOwner()
        .sql(
            "SELECT product_code FROM product p WHERE is_active AND NOT EXISTS ("
                + "SELECT 1 FROM product_recipe_line l JOIN item i USING (item_code)"
                + " WHERE l.product_code = p.product_code AND NOT i.is_active)"
                + " ORDER BY product_code")
        .query(String.class)
        .list();
  }

  // ---- 人 ----

  private static WebClient customerLogIn(int person) {
    var browser = new WebClient(app.port());
    browser.get("/shop/login");
    var response =
        browser.post(
            "/shop/login",
            "email",
            "load-%d@example.com".formatted(person * 10 + 1),
            "password",
            Staff.PASSWORD);
    assertThat(response.statusCode()).isEqualTo(303);
    return browser;
  }

  private static List<WebClient> customersLoggedIn(int count) {
    var browsers = new ArrayList<WebClient>();
    for (var person = 0; person < count; person++) {
      browsers.add(customerLogIn(person));
    }
    return browsers;
  }

  private static List<WebClient> staffLoggedIn(int count) {
    var browsers = new ArrayList<WebClient>();
    for (var i = 0; i < count; i++) {
      var browser = new WebClient(app.port());
      assertThat(browser.logIn(Staff.SATO, Staff.PASSWORD).statusCode()).isIn(302, 303);
      // 送るための印を持つ画面を 1 度開いておく。
      assertThat(browser.get("/bundling").statusCode()).isEqualTo(200);
      browsers.add(browser);
    }
    return browsers;
  }

  private static void pause(long millis) {
    try {
      Thread.sleep(millis);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }

  private static String purchaseKey() {
    return "%032x".formatted(NEXT_KEY.incrementAndGet());
  }

  /** 得意先の 1 回の流れ。暦、下書き、確かめ、確定。 */
  private static void customerRound(
      WebClient browser, List<String> products, int person, int round) {
    var product = products.get((person + round) % products.size());
    MEASUREMENTS.measure("C 暦", () -> browser.get("/shop/products/" + product));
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
    browser.post("/shop/order/draft", fields);
    var review = browser.post("/shop/order/review", fields);
    var matcher = SUBMISSION_KEY.matcher(review.body());
    if (!matcher.find()) {
      return;
    }
    var all = new String[fields.length + 2];
    all[0] = "submissionKey";
    all[1] = matcher.group(1);
    System.arraycopy(fields, 0, all, 2, fields.length);
    var placed = MEASUREMENTS.measure("C 確定", () -> browser.post("/shop/order", all));
    if (placed.statusCode() == 303) {
      CONFIRMED.incrementAndGet();
    }
  }

  /** 待ちきれずに断られた（503）数。測定の結果として数えて残す（この数が 0 かどうかは、記録のほうの lock-timeout で確かめる）。 */
  private static final AtomicInteger BUSY = new AtomicInteger();

  private static void ok(int status) {
    if (status == 503) {
      BUSY.incrementAndGet();
      return;
    }
    assertThat(status).isLessThan(500).isNotEqualTo(403);
  }

  private static void bundleSome(WebClient browser, String prefix, int person) {
    ensurePool();
    var targets = pick("accepted", 2, person * 4);
    if (targets.isEmpty()) {
      return;
    }
    ok(
        MEASUREMENTS
            .measure(
                prefix + "結束",
                () ->
                    browser.post(
                        "/bundling/bundle",
                        fields(targets, "shipDate", TODAY.toString(), "confirmed", "true")))
            .statusCode());
  }

  private static void shipSome(WebClient browser, String prefix, int person) {
    var targets = pick("bundled", 3, person * 3);
    if (targets.isEmpty()) {
      return;
    }
    ok(
        MEASUREMENTS
            .measure(
                prefix + "出荷",
                () -> browser.post("/bundling/ship", fields(targets, "shipDate", TODAY.toString())))
            .statusCode());
  }

  private static void couldNotShipOne(WebClient browser, String prefix, int person) {
    ensurePool();
    var targets = pick("accepted", 1, person * 4 + 3);
    if (targets.isEmpty()) {
      return;
    }
    var target = targets.getFirst();
    ok(
        MEASUREMENTS
            .measure(
                prefix + "出荷できず",
                () ->
                    browser.post(
                        "/bundling/could-not-ship/" + target.number(),
                        "version",
                        String.valueOf(target.version())))
            .statusCode());
  }

  private static void changeOne(WebClient browser, String prefix) {
    var number = nextFuture();
    browser.get("/orders/" + number);
    var version = versionOf(number);
    var date = deliveryOf(number).plusDays(1);
    ok(
        MEASUREMENTS
            .measure(
                prefix + "変更",
                () ->
                    browser.post(
                        "/orders/" + number + "/delivery",
                        "newDate",
                        date.toString(),
                        "version",
                        String.valueOf(version)))
            .statusCode());
  }

  private static void cancelOne(WebClient browser, String prefix) {
    var number = nextFuture();
    browser.get("/orders/" + number);
    var version = versionOf(number);
    ok(
        MEASUREMENTS
            .measure(
                prefix + "取り消し",
                () ->
                    browser.post(
                        "/orders/" + number + "/cancel", "version", String.valueOf(version)))
            .statusCode());
  }

  private static void checkOne(WebClient browser, String prefix) {
    var number = nextFuture();
    var near = ThreadLocalRandom.current().nextInt(4) == 0;
    var date =
        near ? TODAY.plusDays(2) : TODAY.plusDays(12 + ThreadLocalRandom.current().nextInt(60));
    ok(
        MEASUREMENTS
            .measure(prefix + "可否の調べ", () -> browser.get("/orders/" + number + "?newDate=" + date))
            .statusCode());
  }

  /** 接続の使用中の数を、測っている間、一定の間隔で数える（owner の接続で、アプリの利用者の接続だけ）。 */
  private static final class ConnectionSampler implements AutoCloseable {
    private final AtomicLong inUseMax = new AtomicLong();
    private final AtomicLong openMax = new AtomicLong();
    private final Thread thread;
    private volatile boolean running = true;

    ConnectionSampler() {
      var user = database.app().username();
      thread =
          Thread.ofPlatform()
              .daemon()
              .start(() -> {
                while (running) {
                  var row =
                      database
                          .asOwner()
                          .sql(
                              "SELECT count(*) FILTER (WHERE state <> 'idle'), count(*)"
                                  + " FROM pg_stat_activity WHERE datname = current_database()"
                                  + " AND usename = :user")
                          .param("user", user)
                          .query((rs, n) -> new long[] {rs.getLong(1), rs.getLong(2)})
                          .single();
                  inUseMax.accumulateAndGet(row[0], Math::max);
                  openMax.accumulateAndGet(row[1], Math::max);
                  pause(250);
                }
              });
    }

    @Override
    public void close() {
      running = false;
      try {
        thread.join(5_000);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
    }
  }

  // ---- 測定 ----

  @Test
  @Order(1)
  @DisplayName("暦の門を埋めている間の結束指示は、答えまで 95% 2 秒以内（NFR1.38、NFR7.36）")
  void instructionWhileCalendarGateIsFull() throws IOException {
    var products = orderable();
    var customers = customersLoggedIn(50);
    var staff = staffLoggedIn(10);
    var skip = count("order.bundling-instruction-read");
    var gateSkip = READ_GATE_WAITS.size();
    var lockSkip = count("");
    BUSY.set(0);
    var end = System.nanoTime() + Duration.ofMinutes(1).toNanos();
    var results =
        Together.run(
            60,
            person -> {
              if (person < 50) {
                var browser = customers.get(person);
                var round = 0;
                while (System.nanoTime() < end) {
                  // 45 種類の商品の暦を、覚えが切れるたびに計算させる（取り置きなし）。
                  browser.get(
                      "/shop/products/" + products.get((person + round++) % products.size()));
                }
              } else {
                var browser = staff.get(person - 50);
                while (System.nanoTime() < end) {
                  var response = MEASUREMENTS.measure("G 結束指示", () -> browser.get("/bundling"));
                  // 待ちきれて断られた（503）ものも、答えまでの時間に数える（断られた時間が長いほど 95% の値が伸びる）。
                  ok(response.statusCode());
                  pause(1_000);
                }
              }
              return "終わり";
            },
            Duration.ofMinutes(5));
    assertThat(results).containsOnly("終わり");
    var reads = since("order.bundling-instruction-read", skip);
    MEASUREMENTS.note(
        "暦の門を埋めたときの結束指示: 記録 %d 件、millis（門の待ちを含む）の 95%% %d 最大 %d。%s。待ちきれて断られた（503）%d 件、lock-timeout %d 件"
            .formatted(
                reads.size(),
                percentile95(reads, "millis"),
                maximum(reads, "millis"),
                readGateNote(gateSkip),
                BUSY.get(),
                lockTimeouts(lockSkip)));
    MEASUREMENTS.assertWithin("G 結束指示", 100, Duration.ofSeconds(2));
  }

  /** 社内 10 人の、結束、出荷できず、U3 と U4 の変更、U6 の変更の 1 巡。 */
  private static void commonGateTurn(
      WebClient browser, Purchasing purchasing, int person, int turn) {
    switch (turn % 6) {
      case 0 -> bundleSome(browser, "H ", person);
      case 1 -> couldNotShipOne(browser, "H ", person);
      case 2 -> changeOne(browser, "H ");
      case 3 -> shipSome(browser, "H ", person);
      case 4 -> cancelOne(browser, "H ");
      default -> {
        var item = "LOAD-%03d".formatted((person * 7) % ScaleData.ACTIVE_ITEMS);
        var recorded =
            MEASUREMENTS.measure(
                "H 発注の記録",
                () ->
                    purchasing.record(
                        SATO, new NewPurchase(item, 50, null, TODAY.plusDays(10), purchaseKey())));
        if (recorded.isDone()) {
          MEASUREMENTS.measure(
              "H 発注の取り消し", () -> purchasing.cancel(SATO, recorded.value().purchaseNumber(), 1));
        }
      }
    }
  }

  @Test
  @Order(2)
  @DisplayName("確定専用の門を埋めた状態で、社内 10 人が結束、出荷できず、U3、U4、U6 の変更を 5 分（NFR7.40）")
  void commonGateIsHeldWhileOrdersAreConfirmed() throws IOException {
    var products = orderable();
    var purchasing = app.get(Purchasing.class);
    var customers = customersLoggedIn(30);
    var staff = staffLoggedIn(10);
    var skip = count("");
    var bundleSkip = count("order.bundle-completed");
    var couldNotShipSkip = count("order.could-not-ship-completed");
    CONFIRMED.set(0);
    BUSY.set(0);
    var end = System.nanoTime() + Duration.ofMinutes(5).toNanos();
    List<Object> results;
    long inUseMax;
    long openMax;
    try (var sampler = new ConnectionSampler()) {
      results =
          Together.run(
              40,
              person -> {
                if (person < 30) {
                  var browser = customers.get(person);
                  var round = 0;
                  while (System.nanoTime() < end) {
                    customerRound(browser, products, person, round++);
                  }
                } else {
                  var browser = staff.get(person - 30);
                  var turn = 0;
                  while (System.nanoTime() < end) {
                    commonGateTurn(browser, purchasing, person - 30, turn++);
                    pause(1_000);
                  }
                }
                return "終わり";
              },
              Duration.ofMinutes(15));
      inUseMax = sampler.inUseMax.get();
      openMax = sampler.openMax.get();
    }
    assertThat(results).containsOnly("終わり");
    var bundles = since("order.bundle-completed", bundleSkip);
    var couldNotShips = since("order.could-not-ship-completed", couldNotShipSkip);
    var locks = lockTimeouts(skip);
    MEASUREMENTS.note(
        "確定専用の門を埋めたとき: 確定 %d 件、結束 %d 件（共通の門の待ち waitMillis の 95%% %d 最大 %d、列の待ち laneWaitMillis の 95%% %d 最大 %d）、出荷できず %d 件（waitMillis の 95%% %d 最大 %d）、lock-timeout %d 件（社内の操作で 503 になった数 %d）、接続の使用中の最大 %d 本（開いている最大 %d 本）"
            .formatted(
                CONFIRMED.get(),
                bundles.size(),
                percentile95(bundles, "waitMillis"),
                maximum(bundles, "waitMillis"),
                percentile95(bundles, "laneWaitMillis"),
                maximum(bundles, "laneWaitMillis"),
                couldNotShips.size(),
                percentile95(couldNotShips, "waitMillis"),
                maximum(couldNotShips, "waitMillis"),
                locks,
                BUSY.get(),
                inUseMax,
                openMax));
    MEASUREMENTS.note("確定専用の門を埋めたときの lock-timeout の内訳: " + lockTimeoutKinds(skip));
    assertThat(locks).isZero();
    assertThat(bundles).isNotEmpty();
    assertThat(percentile95(bundles, "waitMillis")).as("共通の門の待ち（結束）").isLessThanOrEqualTo(500);
    assertThat(maximum(bundles, "laneWaitMillis")).as("結束の列の待ち").isLessThanOrEqualTo(5_000);
    if (!couldNotShips.isEmpty()) {
      assertThat(percentile95(couldNotShips, "waitMillis"))
          .as("共通の門の待ち（出荷できず）")
          .isLessThanOrEqualTo(500);
    }
    assertThat(inUseMax).as("接続の使用中の最大").isLessThanOrEqualTo(20L);
  }

  /**
   * 社内 1 人の 1 操作。結束指示 30%、結束 5%、出荷 10%、出荷できず 2%、月ごとの件数 3%、S2 10%、U6 の可否の調べ 20%、変更 15%、取り消し
   * 5%。種類は乱数でなく、人と回の番号から決める（37 と 100 は互いに素なので、1 人が 100 回続けると全部の目が 1 回ずつ出る。10 人で 5 分に約 200
   * 回なら、各操作の回数が毎回ほぼ決まる）。
   */
  private static void staffOperation(WebClient browser, int person, int step) {
    var dice = (step * 37 + person * 13) % 100;
    if (dice < 30) {
      ok(MEASUREMENTS.measure("W 結束指示", () -> browser.get("/bundling")).statusCode());
    } else if (dice < 35) {
      bundleSome(browser, "W ", person);
    } else if (dice < 45) {
      shipSome(browser, "W ", person);
    } else if (dice < 47) {
      couldNotShipOne(browser, "W ", person);
    } else if (dice < 50) {
      ok(
          MEASUREMENTS
              .measure("W 月ごとの件数", () -> browser.get("/bundling/could-not-ship-counts"))
              .statusCode());
    } else if (dice < 60) {
      ok(MEASUREMENTS.measure("W S2 の表示", () -> browser.get("/today")).statusCode());
    } else if (dice < 80) {
      checkOne(browser, "W ");
    } else if (dice < 95) {
      changeOne(browser, "W ");
    } else {
      cancelOne(browser, "W ");
    }
  }

  @Test
  @Order(3)
  @DisplayName("通しの負荷: 得意先 50 人と社内 10 人が 5 分（NFR1.46、NFR7.36）")
  void wholeLoad() throws IOException {
    runWholeLoad(() -> {}, 20L);
  }

  /** U8 の仕事（期限の消去、控え、10 件の求め）を重ねた通しの負荷。結果は u8-load.md（NFR1.52、NFR2.33）。 */
  @Test
  @Order(4)
  @DisplayName("通しの負荷に U8 の仕事を重ねる: 期限の消去、控えの作成、求め 10 件（NFR1.52、NFR2.33）")
  void wholeLoadWithPrivacy() throws IOException {
    MEASUREMENTS.write(
        Path.of("build/reports/performance/u7-load.md"), "U7 の負荷の測定", ScaleData.COUNTS);
    MEASUREMENTS = new Measurements();
    MEASUREMENTS.note("U8 の仕事を重ねた通しの負荷。負荷の平均（始め）: %.2f".formatted(load()));
    var owner = database.asOwner();
    PrivacyScaleData.insertHistory(owner, TODAY, 100_001, 36_500, 0, 365);
    for (var n = 1; n <= 10; n++) {
      owner
          .sql(
              """
              INSERT INTO customer (customer_id, name, email, password_proof, is_active, created_at)
              SELECT :id, 'LOAD-求め ' || :n, 'load-req-' || :n || '@example.com',
                     sato.password_proof, true, DATE '2025-01-01'
                FROM staff_member sato WHERE sato.staff_id = 'sato'
              """)
          .param("id", PrivacyScaleData.standardCustomer(n))
          .param("n", n)
          .update();
      PrivacyScaleData.insertOrders(
          owner,
          TODAY,
          PrivacyScaleData.standardCustomer(n),
          80_001 + (n - 1) * 50,
          50,
          "false",
          "shipped",
          "shipped");
    }
    var privacy = app.get(bouquet.privacy.PrivacyProtection.class);
    var staffActor = Actor.staff(Staff.SATO, false);
    var failure = new java.util.concurrent.atomic.AtomicReference<Throwable>();
    Runnable overlay =
        () -> {
          try {
            pause(15_000);
            var counts = MEASUREMENTS.measure("U8 期限の消去（1 回目）", privacy::runRetention);
            MEASUREMENTS.note("期限の消去 1 回目: " + counts);
            pause(15_000);
            var runner =
                new bouquet.testing.ContainerToolRunner(database.container().getContainerId());
            var service =
                new bouquet.privacy.backup.BackupService(
                    runner,
                    java.time.Clock.systemUTC(),
                    Files.createTempDirectory(Path.of("build"), "perf-u8l-own-backups"),
                    "perf",
                    Duration.ofMinutes(10),
                    () -> Long.MAX_VALUE);
            var backupUser =
                new bouquet.shared.database.DatabaseSettings(
                    database.app().url(),
                    bouquet.shared.database.DatabaseSettings.BACKUP,
                    TestDatabase.BACKUP_PASSWORD);
            var backup =
                MEASUREMENTS.measure(
                    "U8 控えの作成",
                    () ->
                        service.create(
                            bouquet.privacy.backup.BackupKind.MANUAL,
                            backupUser,
                            () -> true,
                            true));
            MEASUREMENTS.note("控えの作成（通しの負荷の最中）: " + backup.getClass().getSimpleName());
            pause(30_000);
            var results =
                Together.run(
                    10,
                    person -> {
                      var customer = PrivacyScaleData.standardCustomer(person + 1);
                      var version =
                          database
                              .asOwner()
                              .sql("SELECT version FROM customer WHERE customer_id = :c")
                              .param("c", customer)
                              .query(Integer.class)
                              .single();
                      return MEASUREMENTS.measure(
                          "U8 求め 10 件の同時",
                          () -> privacy.requestErasure(staffActor, customer, version));
                    },
                    Duration.ofMinutes(2));
            MEASUREMENTS.note(
                "求め 10 件の同時: " + results.stream().map(Object::toString).distinct().toList());
            pause(60_000);
            MEASUREMENTS.measure("U8 期限の消去（2 回目）", privacy::runRetention);
          } catch (Throwable e) {
            failure.set(e);
          }
        };
    try {
      runWholeLoad(overlay, 18L);
    } finally {
      MEASUREMENTS.write(
          Path.of("build/reports/performance/u8-load.md"), "U8 の通しの負荷の測定", ScaleData.COUNTS);
    }
    assertThat(failure.get()).as("重ねた U8 の仕事の失敗").isNull();
    MEASUREMENTS.assertWithin("U8 期限の消去", 1, Duration.ofSeconds(60));
    MEASUREMENTS.assertWithin("U8 控えの作成", 1, Duration.ofMinutes(10));
    MEASUREMENTS.assertWithin("U8 求め 10 件", 10, Duration.ofSeconds(2));
    MEASUREMENTS.write(
        Path.of("build/reports/performance/u8-load.md"), "U8 の通しの負荷の測定", ScaleData.COUNTS);
  }

  private static void runWholeLoad(Runnable overlay, long maxInUse) throws IOException {
    var overlayThread = Thread.ofPlatform().daemon().unstarted(overlay);
    var products = orderable();
    var customers = customersLoggedIn(50);
    var staff = staffLoggedIn(10);
    var skip = count("");
    var instructionSkip = count("order.bundling-instruction-read");
    var gateSkip = READ_GATE_WAITS.size();
    CONFIRMED.set(0);
    BUSY.set(0);
    var end = System.nanoTime() + Duration.ofMinutes(5).toNanos();
    overlayThread.start();
    List<Object> results;
    long inUseMax;
    long openMax;
    try (var sampler = new ConnectionSampler()) {
      results =
          Together.run(
              60,
              person -> {
                if (person < 50) {
                  var browser = customers.get(person);
                  var round = 0;
                  while (System.nanoTime() < end) {
                    customerRound(browser, products, person, round++);
                    pause(10_000 + person * 100L);
                  }
                } else {
                  var browser = staff.get(person - 50);
                  var step = 0;
                  while (System.nanoTime() < end) {
                    staffOperation(browser, person - 50, step++);
                    pause(10_000 + ThreadLocalRandom.current().nextInt(10_000));
                  }
                }
                return "終わり";
              },
              Duration.ofMinutes(15));
      inUseMax = sampler.inUseMax.get();
      openMax = sampler.openMax.get();
    }
    try {
      overlayThread.join(Duration.ofMinutes(5));
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
    assertThat(results).containsOnly("終わり");
    var reads = since("order.bundling-instruction-read", instructionSkip);
    var locks = lockTimeouts(skip);
    MEASUREMENTS.note(
        "通しの負荷: 確定 %d 件、結束指示の記録 %d 件（millis の 95%% %d）、%s、lock-timeout %d 件、接続の使用中の最大 %d 本（開いている最大 %d 本）"
            .formatted(
                CONFIRMED.get(),
                reads.size(),
                percentile95(reads, "millis"),
                readGateNote(gateSkip),
                locks,
                inUseMax,
                openMax));
    MEASUREMENTS.note(
        "通しの負荷の lock-timeout の内訳: "
            + lockTimeoutKinds(skip)
            + "（社内の操作で 503 になった数 "
            + BUSY.get()
            + "）");
    assertThat(locks).isZero();
    assertThat(inUseMax).as("接続の使用中の最大").isLessThanOrEqualTo(maxInUse);
    assertThat(readGateP95Millis(gateSkip))
        .as("StaffReadGate の席の待ちの 95%（ms）")
        .isLessThanOrEqualTo(500);
    MEASUREMENTS.assertWithin("W 結束指示", 20, Duration.ofSeconds(2));
    MEASUREMENTS.assertWithin("W S2 の表示", 10, Duration.ofSeconds(2));
    MEASUREMENTS.assertWithin("W 月ごとの件数", 3, Duration.ofSeconds(2));
    MEASUREMENTS.assertWithin("W 結束", 3, Duration.ofSeconds(2));
    MEASUREMENTS.assertWithin("W 出荷", 3, Duration.ofSeconds(2));
    MEASUREMENTS.assertWithin("W 可否の調べ", 10, Duration.ofSeconds(2));
    MEASUREMENTS.assertWithin("W 変更", 5, Duration.ofSeconds(2));
    MEASUREMENTS.assertWithin("C 確定", 20, Duration.ofSeconds(2));
  }
}
