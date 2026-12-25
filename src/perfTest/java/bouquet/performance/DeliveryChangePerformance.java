package bouquet.performance;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.purchasing.NewPurchase;
import bouquet.purchasing.Purchasing;
import bouquet.shared.Actor;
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
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Pattern;
import java.util.stream.Stream;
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
 * 届け日の変更と取り消しの速さ（NFR1.31 から NFR1.37、AC6.1.5）。Step 28 から 31 の測定。
 *
 * <p>規模のデータ（{@link ScaleData}）の上で、画面の要求を受けてから答えまでを測る。結果は build/reports/performance/u6.md。
 */
@Tag("u6")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@DisplayName("届け日の変更と取り消しの速さ（NFR1.31 から NFR1.36、AC6.1.5）")
class DeliveryChangePerformance {
  private static final LocalDate TODAY = LocalDate.of(2026, 4, 1);
  private static final Measurements MEASUREMENTS = new Measurements();

  private static TestDatabase database;
  private static TestApp app;
  private static Path logDirectory;
  private static WebClient staff;
  private static List<String> accepted;

  @BeforeAll
  static void start() throws IOException {
    logDirectory = Files.createTempDirectory(Path.of("build"), "perf-u6-log");
    database = TestDatabase.durable();
    app =
        TestApp.web(
            database.app(),
            new TestClock("2026-04-01T00:15:00Z"),
            context ->
                context.registerBean(
                    "slowJudgement", BeanPostProcessor.class, () -> new SlowJudgement()),
            "bouquet.log-directory=" + logDirectory);
    Staff.createSatoWithPassword(app);
    ScaleData.insert(database.asOwner(), TODAY);
    // 受付済みで、届け日が今日 + 10 日から + 80 日の受注（使用予定を持つ）。
    accepted =
        database
            .asOwner()
            .sql(
                "SELECT order_number FROM shop_order WHERE status = 'accepted'"
                    + " AND delivery_date BETWEEN DATE '2026-04-11' AND DATE '2026-06-20'"
                    + " AND order_number <= 'O036500' ORDER BY order_number")
            .query(String.class)
            .list();
    assertThat(accepted).hasSizeGreaterThan(500);
    staff = new WebClient(app.port());
    staff.logIn(Staff.SATO, Staff.PASSWORD);
    MEASUREMENTS.note("負荷の平均（始め）: %.2f".formatted(load()));
  }

  @AfterAll
  static void finish() throws IOException {
    MEASUREMENTS.note("負荷の平均（終わり）: %.2f".formatted(load()));
    var log = TestLog.read(logDirectory);
    for (var event : List.of("order.delivery-changed", "order.cancel-completed")) {
      var lines = log.events(event);
      MEASUREMENTS.note(
          "%s の件数 %d、millis の平均 %.1f、最大 %d"
              .formatted(
                  event,
                  lines.size(),
                  lines.stream().mapToLong(line -> line.get("millis").asLong()).average().orElse(0),
                  lines.stream().mapToLong(line -> line.get("millis").asLong()).max().orElse(0)));
    }
    var rejected = log.events("order.change-rejected");
    MEASUREMENTS.note(
        "lock-timeout の件数: "
            + rejected.stream()
                .filter(line -> "lock-timeout".equals(line.get("reason").asString()))
                .count());
    MEASUREMENTS.write(Path.of("build/reports/performance/u6.md"), "U6 の速さの測定", ScaleData.COUNTS);
    app.close();
  }

  private static double load() {
    return ManagementFactory.getOperatingSystemMXBean().getSystemLoadAverage();
  }

  /**
   * K7 の {@code judgeShipDates} だけを、{@link #JUDGE_DELAY} の間だけ遅らせる（Step 31）。本体のコードには何も足さず、
   * 起動のときにテストが部品を包む。
   */
  private static final AtomicLong JUDGE_DELAY = new AtomicLong();

  private static final AtomicInteger JUDGE_CALLS = new AtomicInteger();

  private static final class SlowJudgement implements BeanPostProcessor {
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
                var delay = JUDGE_DELAY.get();
                if (invocation.getMethod().getName().startsWith("judgeShipDate")) {
                  JUDGE_CALLS.incrementAndGet();
                }
                // 確かめは、今の日が受けられるかを judgeShipDate で、近い日を judgeShipDates で調べる。両方を遅らせる。
                // 変更の取引の中の判定は同じ部品の中の呼び出しで、この包みを通らない。
                if (delay > 0 && invocation.getMethod().getName().startsWith("judgeShipDate")) {
                  Thread.sleep(delay);
                }
                return invocation.proceed();
              });
      return factory.getProxy();
    }
  }

  /** ログの、始めの件数より後の行（その測定だけの行）。 */
  private static List<JsonNode> since(String event, int skip) throws IOException {
    var all = TestLog.read(logDirectory).events(event);
    return all.subList(Math.min(skip, all.size()), all.size());
  }

  private static int count(String event) throws IOException {
    return TestLog.read(logDirectory).events(event).size();
  }

  private static long percentile95(List<JsonNode> lines, String field) {
    var sorted = lines.stream().mapToLong(line -> line.get(field).asLong()).sorted().toArray();
    return sorted.length == 0 ? -1 : sorted[(int) Math.ceil(sorted.length * 0.95) - 1];
  }

  private static double mean(List<JsonNode> lines, String field) {
    return lines.stream().mapToLong(line -> line.get(field).asLong()).average().orElse(-1);
  }

  private static long lockTimeouts(int skipRejected, int skipOrderRejected) throws IOException {
    return Stream.concat(
            since("order.change-rejected", skipRejected).stream(),
            since("order.rejected", skipOrderRejected).stream())
        .filter(line -> "lock-timeout".equals(line.path("reason").asString()))
        .count();
  }

  private static String order(int index) {
    return accepted.get(index % accepted.size());
  }

  // ---- Step 28 ----

  @Test
  @Order(1)
  @DisplayName("確かめは 95% 2 秒以内、近い日の案内（材料が足りない日）は 95% 3 秒以内（NFR1.31、NFR1.32）")
  void checksAreFast() {
    for (var i = 0; i < 100; i++) {
      var number = order(i);
      var date = TODAY.plusDays(12 + i % 60);
      var response =
          MEASUREMENTS.measure("確かめ", () -> staff.get("/orders/" + number + "?newDate=" + date));
      assertThat(response.statusCode()).isEqualTo(200);
    }
    // 近い日の案内が出る確かめ: 発注が間に合わない最短の日（今日 + 2 日）へ。
    for (var i = 0; i < 100; i++) {
      var number = order(200 + i);
      var date = TODAY.plusDays(2);
      var response =
          MEASUREMENTS.measure(
              "確かめ（近い日つき）", () -> staff.get("/orders/" + number + "?newDate=" + date));
      assertThat(response.statusCode()).isEqualTo(200);
    }
    MEASUREMENTS.assertWithin("確かめ", 100, Duration.ofSeconds(2));
    MEASUREMENTS.assertWithin("確かめ（近い日つき）", 100, Duration.ofSeconds(3));
  }

  // ---- Step 29 ----

  @Test
  @Order(2)
  @DisplayName("変更と取り消しは 95% 2 秒以内（NFR1.33、NFR1.34）")
  void changesAndCancelsAreFast() throws IOException {
    for (var i = 0; i < 60; i++) {
      var number = order(300 + i);
      var version = versionOf(number);
      var date = delivery(number).plusDays(1);
      var response =
          MEASUREMENTS.measure(
              "変更",
              () ->
                  staff.post(
                      "/orders/" + number + "/delivery",
                      "newDate",
                      date.toString(),
                      "version",
                      String.valueOf(version)));
      assertThat(response.statusCode()).isEqualTo(303);
    }
    for (var i = 0; i < 40; i++) {
      var number = order(400 + i);
      var version = versionOf(number);
      var response =
          MEASUREMENTS.measure(
              "取り消し",
              () ->
                  staff.post("/orders/" + number + "/cancel", "version", String.valueOf(version)));
      assertThat(response.statusCode()).isEqualTo(303);
    }
    MEASUREMENTS.assertWithin("変更", 60, Duration.ofSeconds(2));
    MEASUREMENTS.assertWithin("取り消し", 40, Duration.ofSeconds(2));
    // 取引の中の時間（txMillis）と、門と接続の待ち（waitMillis）は、開発者の記録から読む（NFR1.33、NFR1.34）。
    for (var event : List.of("order.delivery-changed", "order.cancel-completed")) {
      var lines = since(event, 0);
      assertThat(lines).hasSizeGreaterThanOrEqualTo(40);
      MEASUREMENTS.note(
          "%s: txMillis の平均 %.1f（95%% %d、最大 %d）、waitMillis の平均 %.1f（95%% %d）、millis の平均 %.1f"
              .formatted(
                  event,
                  mean(lines, "txMillis"),
                  percentile95(lines, "txMillis"),
                  lines.stream().mapToLong(line -> line.get("txMillis").asLong()).max().orElse(0),
                  mean(lines, "waitMillis"),
                  percentile95(lines, "waitMillis"),
                  mean(lines, "millis")));
      assertThat(mean(lines, "txMillis")).as(event + " の取引の中の平均").isLessThanOrEqualTo(100.0);
      assertThat(percentile95(lines, "txMillis"))
          .as(event + " の取引の中の 95%")
          .isLessThanOrEqualTo(500);
    }
  }

  // ---- Step 30 ----

  @Test
  @Order(3)
  @DisplayName("履歴の表示は 95% 2 秒以内。確かめ、変更、履歴の表示の通しが 10 秒以内（AC6.1.5、5 回）")
  void historyAndWalkthroughAreFast() {
    var heavy =
        database
            .asOwner()
            .sql(
                "SELECT order_number FROM order_delivery_change GROUP BY order_number"
                    + " HAVING count(*) = 20 ORDER BY 1")
            .query(String.class)
            .list();
    assertThat(heavy).hasSize(10);
    for (var i = 0; i < 100; i++) {
      var number = heavy.get(i % heavy.size());
      var response = MEASUREMENTS.measure("履歴の表示", () -> staff.get("/orders/" + number));
      assertThat(response.statusCode()).isEqualTo(200);
      assertThat(response.body()).contains("届け日の変更の履歴");
    }
    MEASUREMENTS.assertWithin("履歴の表示", 100, Duration.ofSeconds(2));
    for (var trial = 0; trial < 5; trial++) {
      var number = order(600 + trial);
      var started = System.nanoTime();
      staff.get("/orders/" + number);
      var date = delivery(number).plusDays(2);
      staff.get("/orders/" + number + "?newDate=" + date);
      var version = versionOf(number);
      var changed =
          staff.post(
              "/orders/" + number + "/delivery",
              "newDate",
              date.toString(),
              "version",
              String.valueOf(version));
      assertThat(changed.statusCode()).isEqualTo(303);
      var shown = staff.get("/orders/" + number + "?changed=true");
      assertThat(shown.body()).contains("に変更しました。");
      var taken = Duration.ofNanos(System.nanoTime() - started);
      MEASUREMENTS.note("AC6.1.5 の通し %d 回目: %d ms".formatted(trial + 1, taken.toMillis()));
      assertThat(taken).isLessThanOrEqualTo(Duration.ofSeconds(10));
    }
  }

  // ---- Step 31（読み取りの遅れの近似）----

  @Test
  @Order(4)
  @DisplayName("judgeShipDates を 2 秒遅らせ、暦の門を埋めても、変更の取引の増えは 0.1 秒以下（NFR1.36）")
  void slowReadsDoNotSlowTransactions() throws IOException {
    var quiet = changeOnce(700);
    var changedBefore = count("order.delivery-changed");
    JUDGE_DELAY.set(2_000);
    var delayedFrom = System.nanoTime();
    List<Object> results;
    try {
      results =
          Together.run(
              7,
              person -> {
                if (person == 0) {
                  try {
                    // 読み取りが門の席を埋めて、遅れの中にいる間に変える。
                    Thread.sleep(500);
                  } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                  }
                  return changeOnce(701);
                }
                for (var i = 0; i < 3; i++) {
                  staff.get(
                      "/orders/" + order(800 + person * 20 + i) + "?newDate=" + TODAY.plusDays(2));
                }
                return 0L;
              },
              Duration.ofMinutes(3));
    } finally {
      JUDGE_DELAY.set(0);
    }
    var busy = (Long) results.getFirst();
    // 遅れが本当に効いていた証拠: 確かめを 3 回続けた人は、2 秒ずつ待たされている。
    assertThat(JUDGE_CALLS.get()).as("包んだ部品を通った呼び出し").isPositive();
    assertThat(Duration.ofNanos(System.nanoTime() - delayedFrom))
        .isGreaterThanOrEqualTo(Duration.ofSeconds(6));
    var changedLines = since("order.delivery-changed", changedBefore - 1);
    MEASUREMENTS.note(
        "judgeShipDates を 2 秒遅らせたとき: 変更の取引の時間 静かなとき %d ms、遅れの中 %d ms（取引の中 txMillis %d ms）"
            .formatted(quiet, busy, changedLines.getLast().get("txMillis").asLong()));
    assertThat(busy - quiet).isLessThanOrEqualTo(100L);
  }

  // ---- Step 32（通しの負荷）----

  private static final Pattern SUBMISSION_KEY =
      Pattern.compile("name=\"submissionKey\"[^>]*value=\"([^\"]+)\"");
  private static final Actor SATO = Actor.staff(Staff.SATO, true);
  private static final AtomicInteger NEXT_ORDER = new AtomicInteger(1000);
  private static final AtomicInteger NEXT_KEY = new AtomicInteger(5_000_000);
  private static final AtomicInteger CONFIRMED = new AtomicInteger();

  private static String purchaseKey() {
    return "%032x".formatted(NEXT_KEY.incrementAndGet());
  }

  /** 得意先も、負荷が始まる前に入っておく。同時に入る数は、パスワードの確かめの枠（U5）が決めるため、この測定の対象にしない。 */
  private static List<WebClient> customersLoggedIn(int count) {
    var browsers = new java.util.ArrayList<WebClient>();
    for (var person = 0; person < count; person++) {
      browsers.add(customerLogIn(person));
    }
    return browsers;
  }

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

  /** 担当者は、負荷が始まる前に入っておく（入る操作は、この測定の対象ではない）。 */
  private static List<WebClient> staffLoggedIn(int count) {
    var browsers = new java.util.ArrayList<WebClient>();
    for (var i = 0; i < count; i++) {
      var browser = new WebClient(app.port());
      assertThat(browser.logIn(Staff.SATO, Staff.PASSWORD).statusCode()).isIn(302, 303);
      browsers.add(browser);
    }
    return browsers;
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

  private static void pause(long millis) {
    try {
      Thread.sleep(millis);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }

  /** 担当者の 1 操作。確かめ 70%、変更 20%、取り消し 5%、履歴 5%。 */
  private static void staffOperation(WebClient browser, String prefix) {
    var number = order(NEXT_ORDER.incrementAndGet());
    var dice = ThreadLocalRandom.current().nextInt(100);
    if (dice < 70) {
      var near = ThreadLocalRandom.current().nextInt(4) == 0;
      var date = near ? TODAY.plusDays(2) : TODAY.plusDays(12 + dice % 60);
      var response =
          MEASUREMENTS.measure(
              near ? prefix + "確かめ（近い日つき）" : prefix + "確かめ",
              () -> browser.get("/orders/" + number + "?newDate=" + date));
      assertThat(response.statusCode()).isLessThan(500).isNotEqualTo(403);
    } else if (dice < 90) {
      // 担当者は、受注の画面を開いてから変える（送るための印も、この画面から来る）。
      browser.get("/orders/" + number);
      var version = versionOf(number);
      var date = delivery(number).plusDays(1);
      var response =
          MEASUREMENTS.measure(
              prefix + "変更",
              () ->
                  browser.post(
                      "/orders/" + number + "/delivery",
                      "newDate",
                      date.toString(),
                      "version",
                      String.valueOf(version)));
      assertThat(response.statusCode()).isLessThan(500).isNotEqualTo(403);
    } else if (dice < 95) {
      browser.get("/orders/" + number);
      var version = versionOf(number);
      var response =
          MEASUREMENTS.measure(
              prefix + "取り消し",
              () ->
                  browser.post(
                      "/orders/" + number + "/cancel", "version", String.valueOf(version)));
      assertThat(response.statusCode()).isLessThan(500).isNotEqualTo(403);
    } else {
      var response = MEASUREMENTS.measure(prefix + "履歴の表示", () -> browser.get("/orders/" + number));
      assertThat(response.statusCode()).isLessThan(500).isNotEqualTo(403);
    }
  }

  @Test
  @Order(5)
  @DisplayName("通しの負荷: 得意先 50 人と担当者 10 人が 5 分（NFR1.37、NFR7.29）")
  void wholeLoad() throws IOException {
    var products = orderable();
    var checkedBefore = count("order.delivery-change-checked");
    var changeRejected = count("order.change-rejected");
    var orderRejected = count("order.rejected");
    var changedBefore = count("order.delivery-changed");
    var customerBrowsers = customersLoggedIn(50);
    var staffBrowsers = staffLoggedIn(10);
    CONFIRMED.set(0);
    var end = System.nanoTime() + Duration.ofMinutes(5).toNanos();
    var results =
        Together.run(
            60,
            person -> {
              if (person < 50) {
                var browser = customerBrowsers.get(person);
                var round = 0;
                while (System.nanoTime() < end) {
                  customerRound(browser, products, person, round++);
                  pause(10_000 + person * 100L);
                }
              } else {
                var browser = staffBrowsers.get(person - 50);
                while (System.nanoTime() < end) {
                  staffOperation(browser, "L ");
                  pause(10_000 + ThreadLocalRandom.current().nextInt(10_000));
                }
              }
              return "終わり";
            },
            Duration.ofMinutes(15));
    assertThat(results).containsOnly("終わり");
    var checked = since("order.delivery-change-checked", checkedBefore);
    var changed = since("order.delivery-changed", changedBefore);
    MEASUREMENTS.note(
        "通しの負荷: 確定 %d 件、確かめの記録 %d 件（millis の 95%% %d、waitMillis の 95%% %d、waitMillis の最大 %d）、変更 %d 件（txMillis の平均 %.1f、95%% %d）"
            .formatted(
                CONFIRMED.get(),
                checked.size(),
                percentile95(checked, "millis"),
                percentile95(checked, "waitMillis"),
                checked.stream().mapToLong(line -> line.get("waitMillis").asLong()).max().orElse(0),
                changed.size(),
                mean(changed, "txMillis"),
                percentile95(changed, "txMillis")));
    MEASUREMENTS.note("通しの負荷の lock-timeout の件数: " + lockTimeouts(changeRejected, orderRejected));
    assertThat(lockTimeouts(changeRejected, orderRejected)).isZero();
    MEASUREMENTS.assertWithin("L 確かめ", 20, Duration.ofSeconds(2));
    MEASUREMENTS.assertWithin("L 確かめ（近い日つき）", 5, Duration.ofSeconds(3));
    MEASUREMENTS.assertWithin("L 変更", 10, Duration.ofSeconds(2));
    MEASUREMENTS.assertWithin("L 履歴の表示", 3, Duration.ofSeconds(2));
    if (!changed.isEmpty()) {
      assertThat(mean(changed, "txMillis")).isLessThanOrEqualTo(100.0);
      assertThat(percentile95(changed, "txMillis")).isLessThanOrEqualTo(500);
    }
  }

  // ---- Step 33（暦の門と共通の門）----

  @Test
  @Order(6)
  @DisplayName("得意先が暦の門を埋める間の担当者の確かめ（NFR7.29、NFR1.31）")
  void calendarGateIsFilledByCustomers() throws IOException {
    var products = orderable();
    var checkedBefore = count("order.delivery-change-checked");
    var customerBrowsers = customersLoggedIn(50);
    var staffBrowsers = staffLoggedIn(3);
    var end = System.nanoTime() + Duration.ofMinutes(1).toNanos();
    var results =
        Together.run(
            53,
            person -> {
              if (person < 50) {
                var browser = customerBrowsers.get(person);
                var round = 0;
                while (System.nanoTime() < end) {
                  // 45 種類の商品の暦を、覚えが切れるたびに計算させる。
                  var product = products.get((person + round++) % products.size());
                  browser.get("/shop/products/" + product);
                }
              } else {
                var browser = staffBrowsers.get(person - 50);
                while (System.nanoTime() < end) {
                  var number = order(NEXT_ORDER.incrementAndGet());
                  var response =
                      MEASUREMENTS.measure(
                          "G 確かめ（近い日つき）",
                          () -> browser.get("/orders/" + number + "?newDate=" + TODAY.plusDays(2)));
                  assertThat(response.statusCode()).isLessThan(500).isNotEqualTo(403);
                  pause(1_000);
                }
              }
              return "終わり";
            },
            Duration.ofMinutes(5));
    assertThat(results).containsOnly("終わり");
    var checked = since("order.delivery-change-checked", checkedBefore);
    MEASUREMENTS.note(
        "暦の門を埋めたとき: 確かめの記録 %d 件、millis の 95%% %d（最大 %d）、waitMillis の 95%% %d（最大 %d）"
            .formatted(
                checked.size(),
                percentile95(checked, "millis"),
                checked.stream().mapToLong(line -> line.get("millis").asLong()).max().orElse(0),
                percentile95(checked, "waitMillis"),
                checked.stream()
                    .mapToLong(line -> line.get("waitMillis").asLong())
                    .max()
                    .orElse(0)));
    assertThat(checked).hasSizeGreaterThanOrEqualTo(60);
    assertThat(percentile95(checked, "millis")).as("確かめの millis の 95%").isLessThanOrEqualTo(2_000);
  }

  @Test
  @Order(7)
  @DisplayName("確定の門を埋めた状態で、担当者 10 人が変更、取り消し、U3 と U4 の変更を 5 分（NFR7.30）")
  void commonGateIsHeldWhileOrdersAreConfirmed() throws IOException {
    var products = orderable();
    var purchasing = app.get(Purchasing.class);
    var changeRejected = count("order.change-rejected");
    var orderRejected = count("order.rejected");
    var changedBefore = count("order.delivery-changed");
    var cancelledBefore = count("order.cancel-completed");
    var customerBrowsers = customersLoggedIn(30);
    var staffBrowsers = staffLoggedIn(10);
    CONFIRMED.set(0);
    var end = System.nanoTime() + Duration.ofMinutes(5).toNanos();
    var results =
        Together.run(
            40,
            person -> {
              if (person < 30) {
                var browser = customerBrowsers.get(person);
                var round = 0;
                while (System.nanoTime() < end) {
                  customerRound(browser, products, person, round++);
                }
              } else {
                var browser = staffBrowsers.get(person - 30);
                var item = "LOAD-%03d".formatted((person * 7) % ScaleData.ACTIVE_ITEMS);
                var turn = 0;
                while (System.nanoTime() < end) {
                  switch (turn++ % 4) {
                    case 0 -> staffChange(browser);
                    case 1 -> staffCancel(browser);
                    default -> {
                      // U3 と U4 の変更: 発注を記録して、取り消す。
                      var recorded =
                          MEASUREMENTS.measure(
                              "H 発注の記録",
                              () ->
                                  purchasing.record(
                                      SATO,
                                      new NewPurchase(
                                          item, 50, null, TODAY.plusDays(10), purchaseKey())));
                      if (recorded.isDone()) {
                        MEASUREMENTS.measure(
                            "H 発注の取り消し",
                            () -> purchasing.cancel(SATO, recorded.value().purchaseNumber(), 1));
                      }
                    }
                  }
                  pause(1_000);
                }
              }
              return "終わり";
            },
            Duration.ofMinutes(15));
    assertThat(results).containsOnly("終わり");
    var changed = since("order.delivery-changed", changedBefore);
    var cancelled = since("order.cancel-completed", cancelledBefore);
    var locks = lockTimeouts(changeRejected, orderRejected);
    MEASUREMENTS.note(
        "確定の門を埋めたとき: 確定 %d 件、変更 %d 件（waitMillis の 95%% %d、最大 %d）、取り消し %d 件（waitMillis の 95%% %d、最大 %d）、lock-timeout %d 件"
            .formatted(
                CONFIRMED.get(),
                changed.size(),
                percentile95(changed, "waitMillis"),
                changed.stream().mapToLong(line -> line.get("waitMillis").asLong()).max().orElse(0),
                cancelled.size(),
                percentile95(cancelled, "waitMillis"),
                cancelled.stream()
                    .mapToLong(line -> line.get("waitMillis").asLong())
                    .max()
                    .orElse(0),
                locks));
    assertThat(locks).isZero();
    assertThat(changed).isNotEmpty();
    assertThat(percentile95(changed, "waitMillis")).as("共通の門の待ち（変更）").isLessThanOrEqualTo(5_000);
    if (!cancelled.isEmpty()) {
      assertThat(percentile95(cancelled, "waitMillis"))
          .as("共通の門の待ち（取り消し）")
          .isLessThanOrEqualTo(5_000);
    }
  }

  private static void staffChange(WebClient browser) {
    var number = order(NEXT_ORDER.incrementAndGet());
    browser.get("/orders/" + number);
    var version = versionOf(number);
    var date = delivery(number).plusDays(1);
    var response =
        MEASUREMENTS.measure(
            "H 変更",
            () ->
                browser.post(
                    "/orders/" + number + "/delivery",
                    "newDate",
                    date.toString(),
                    "version",
                    String.valueOf(version)));
    assertThat(response.statusCode()).isLessThan(500).isNotEqualTo(403);
  }

  private static void staffCancel(WebClient browser) {
    var number = order(NEXT_ORDER.incrementAndGet());
    browser.get("/orders/" + number);
    var version = versionOf(number);
    var response =
        MEASUREMENTS.measure(
            "H 取り消し",
            () ->
                browser.post("/orders/" + number + "/cancel", "version", String.valueOf(version)));
    assertThat(response.statusCode()).isLessThan(500).isNotEqualTo(403);
  }

  private static long changeOnce(int index) {
    var number = order(index);
    var version = versionOf(number);
    var date = delivery(number).plusDays(3);
    var started = System.nanoTime();
    var response =
        staff.post(
            "/orders/" + number + "/delivery",
            "newDate",
            date.toString(),
            "version",
            String.valueOf(version));
    assertThat(response.statusCode()).isEqualTo(303);
    return Duration.ofNanos(System.nanoTime() - started).toMillis();
  }

  private static int versionOf(String number) {
    return database
        .asOwner()
        .sql("SELECT version FROM shop_order WHERE order_number = :n")
        .param("n", number)
        .query(Integer.class)
        .single();
  }

  private static LocalDate delivery(String number) {
    return database
        .asOwner()
        .sql("SELECT delivery_date FROM shop_order WHERE order_number = :n")
        .param("n", number)
        .query(LocalDate.class)
        .single();
  }
}
