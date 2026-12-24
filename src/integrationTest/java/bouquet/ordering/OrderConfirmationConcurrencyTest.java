package bouquet.ordering;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.catalog.Catalog;
import bouquet.catalog.ProductInput;
import bouquet.purchasing.NewPurchase;
import bouquet.purchasing.Purchasing;
import bouquet.shared.Actor;
import bouquet.shared.Result;
import bouquet.shared.database.BusyException;
import bouquet.shared.database.Transactions;
import bouquet.stockplanning.Disposal;
import bouquet.stockplanning.StockPlanning;
import bouquet.testing.TestDatabase;
import bouquet.testing.TestLog;
import bouquet.testing.Together;
import java.io.IOException;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@Tag("u5")
@DisplayName("確定の待ち、門、ロック、押さえる順（BR31.11、BR31.12、BR35.2、NFR7.17 から NFR7.19、NFR1.25）")
class OrderConfirmationConcurrencyTest {
  @TempDir static Path logs;

  private static OrderCase orders;
  private static Ordering ordering;

  @BeforeAll
  static void start() {
    orders = new OrderCase(TestDatabase.migrated(), "bouquet.log-directory=" + logs);
    ordering = orders.app.get(Ordering.class);
  }

  @AfterAll
  static void stop() {
    orders.close();
  }

  @BeforeEach
  void prepare() {
    orders.clear();
  }

  private static String key() {
    return UUID.randomUUID().toString();
  }

  private static OrderRequest request(String product) {
    return OrderCase.request(key(), product, OrderCase.DELIVERY);
  }

  private static void report(String about, Object value) {
    System.out.println("[測定] " + about + ": " + value + "（負荷の平均 " + load() + "）");
  }

  private static String load() {
    return "%.1f"
        .formatted(
            java.lang.management.ManagementFactory.getOperatingSystemMXBean()
                .getSystemLoadAverage());
  }

  /** 席を持ったまま待つ仕事を count 件動かす。release を数えると、全部返る。 */
  private static List<Thread> hold(int count, Runnable work) {
    var threads = new ArrayList<Thread>();
    for (var i = 0; i < count; i++) {
      var thread =
          Thread.ofPlatform()
              .start(() -> {
                try {
                  work.run();
                } catch (RuntimeException e) {
                  // 席を持てなかった仕事は、ここでは使わない。
                }
              });
      threads.add(thread);
    }
    return threads;
  }

  // ---- 通常と集中 ----

  @Test
  @DisplayName("通常: 50 人が別々の単品を使う商品を 20 回ずつ確定しても、lock-timeout は 0 件で、確定の答えは 2 秒以内（95%）")
  void normalLoad() throws IOException {
    var customers = new ArrayList<Actor>();
    for (var i = 0; i < 50; i++) {
      var code = "N%03d".formatted(i);
      orders.item(code, 100);
      orders.product("P" + code, code);
      customers.add(orders.customer());
    }
    var millis = new java.util.concurrent.CopyOnWriteArrayList<Long>();

    var results =
        Together.run(
            50,
            person -> {
              var mine = new ArrayList<Result<Confirmed>>();
              for (var n = 0; n < 20; n++) {
                var begun = System.nanoTime();
                mine.add(
                    ordering.confirmOrder(
                        customers.get(person), request("PN%03d".formatted(person))));
                millis.add(Duration.ofNanos(System.nanoTime() - begun).toMillis());
              }
              return mine;
            },
            Duration.ofMinutes(2));

    var all =
        results.stream()
            .flatMap(one -> ((List<?>) one).stream())
            .map(one -> (Result<?>) one)
            .toList();
    assertThat(all).hasSize(1000);
    assertThat(all.stream().filter(one -> !one.isDone()).map(one -> one.refusal().reason()))
        .doesNotContain(OrderConfirmation.LOCK_TIMEOUT);
    assertThat(all).allMatch(Result::isDone);
    assertThat(orders.count("SELECT count(*) FROM shop_order")).isEqualTo(1000);
    var sorted = millis.stream().sorted().toList();
    var p95 = sorted.get((int) Math.ceil(sorted.size() * 0.95) - 1);
    var confirmed = TestLog.read(logs).events("order.confirmed");
    var meanTx =
        confirmed.stream().mapToLong(event -> event.get("txMillis").asLong()).average().orElse(-1);
    report(
        "通常 1,000 件の確定 95%",
        p95 + " ミリ秒、最大 " + sorted.getLast() + " ミリ秒、取引の中の平均 %.1f ミリ秒".formatted(meanTx));
    assertThat(p95).isLessThanOrEqualTo(2000L);
    // 取引の中の平均 0.1 秒（NFR1.25）の厳しい確かめは、perfTest の OrderingPerformance にある。
    // この PC は他の仕事と共有で、負荷が 30 から 120 の間を動くため、ここでは「桁違いに遅い」ことだけを確かめる。
    assertThat(meanTx).isLessThanOrEqualTo(500.0);
  }

  @Test
  @DisplayName("集中: 50 人が同じ単品を取り合っても、受けられた件数は在庫の分だけで、lock-timeout は 5 件以内。出た件は何も変えず、同じ番号でやり直せる")
  void concentratedLoad() {
    orders.item("SH01", 25);
    orders.product("SHP", "SH01");
    var customers = new ArrayList<Actor>();
    var keys = new ArrayList<String>();
    for (var i = 0; i < 50; i++) {
      customers.add(orders.customer());
      keys.add(key());
    }

    var results =
        Together.run(
            50,
            person ->
                ordering.confirmOrder(
                    customers.get(person),
                    OrderCase.request(keys.get(person), "SHP", OrderCase.DELIVERY)),
            Duration.ofMinutes(2));

    var typed = results.stream().map(one -> (Result<?>) one).toList();
    var timeouts =
        typed.stream()
            .filter(one ->
                !one.isDone() && one.refusal().reason().equals(OrderConfirmation.LOCK_TIMEOUT))
            .count();
    report(
        "集中 50 人の lock-timeout",
        timeouts + " 件、受けた " + typed.stream().filter(Result::isDone).count() + " 件");
    assertThat(timeouts).isLessThanOrEqualTo(5);
    // 出た件は何も変えず、同じ番号でやり直せる。
    for (var person = 0; person < 50; person++) {
      var one = typed.get(person);
      if (!one.isDone() && one.refusal().reason().equals(OrderConfirmation.LOCK_TIMEOUT)) {
        assertThat(
                orders.count(
                    "SELECT count(*) FROM shop_order WHERE customer_id = '%s'"
                        .formatted(customers.get(person).id())))
            .isZero();
        ordering.confirmOrder(
            customers.get(person), OrderCase.request(keys.get(person), "SHP", OrderCase.DELIVERY));
      }
    }
    assertThat(orders.count("SELECT count(*) FROM shop_order")).isEqualTo(25);
    assertThat(orders.count("SELECT count(DISTINCT order_number) FROM planned_use")).isEqualTo(25);
  }

  // ---- ロックと門 ----

  @Test
  @DisplayName("ロックを 6 秒保つ操作があると、確定は 5 秒で lock-timeout になり、何も変えず、入力は下書きに残る")
  void lockHeldForSixSeconds() throws SQLException {
    orders.item("LK01", 10);
    orders.product("LKP", "LK01");
    var customer = orders.customer();
    var owner = orders.database.owner();
    try (var holder =
        DriverManager.getConnection(orders.database.url(), owner.username(), owner.password())) {
      holder.setAutoCommit(false);
      holder.createStatement().execute("SELECT 1 FROM item WHERE item_code = 'LK01' FOR UPDATE");
      var begun = System.nanoTime();

      var result = ordering.confirmOrder(customer, request("LKP"));

      var seconds = Duration.ofNanos(System.nanoTime() - begun).toMillis() / 1000.0;
      report("ロックで待った秒", seconds);
      assertThat(result.isDone()).isFalse();
      assertThat(result.refusal().reason()).isEqualTo(OrderConfirmation.LOCK_TIMEOUT);
      assertThat(seconds).isBetween(4.5, 8.0);
      holder.rollback();
    }
    assertThat(orders.count("SELECT count(*) FROM shop_order")).isZero();
    assertThat(orders.count("SELECT count(*) FROM planned_use")).isZero();
    assertThat(orders.count("SELECT count(*) FROM order_draft")).isEqualTo(1);
  }

  @Test
  @DisplayName(
      "確定の門を 6 件の長い操作で埋めると、7 件目は 5 秒で lock-timeout になる。門が埋まっていても U3、U4 の書き込み、暦、履歴、ログイン、下書きの保存は影響を受けない")
  void orderGateFull() throws Exception {
    orders.item("GT01", 10);
    orders.product("GTP", "GT01");
    var customer = orders.customer();
    var gate = orders.app.get(OrderGate.class);
    var release = new CountDownLatch(1);
    var inside = new CountDownLatch(6);
    var holders =
        hold(
            6,
            () ->
                gate.run(() -> {
                  inside.countDown();
                  try {
                    release.await(30, TimeUnit.SECONDS);
                  } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                  }
                  return 0;
                }));
    assertThat(inside.await(10, TimeUnit.SECONDS)).isTrue();
    try {
      var transactions = orders.app.get(Transactions.class);
      var begun = System.nanoTime();
      // U3、U4 の書き込みは、確定の門を使わない。
      var written = transactions.runChangingStock(Actor.staff("sato", true), () -> Result.done(1));
      assertThat(written.isDone()).isTrue();
      assertThat(Duration.ofNanos(System.nanoTime() - begun)).isLessThan(Duration.ofSeconds(2));
      // 暦、履歴、下書きの保存は、確定の門の外。
      var calendarBegun = System.nanoTime();
      orders.app.get(CalendarService.class).getCalendar("GTP");
      ordering.listHistory(customer, 1);
      orders.app.get(OrderDrafts.class).saveDraft(customer.id(), OrderDraft.empty());
      assertThat(Duration.ofNanos(System.nanoTime() - calendarBegun))
          .isLessThan(Duration.ofSeconds(3));

      var seventhBegun = System.nanoTime();
      var seventh = ordering.confirmOrder(customer, request("GTP"));
      var seconds = Duration.ofNanos(System.nanoTime() - seventhBegun).toMillis() / 1000.0;
      report("確定の門が満席のときの 7 件目の秒", seconds);
      assertThat(seventh.refusal().reason()).isEqualTo(OrderConfirmation.LOCK_TIMEOUT);
      assertThat(seconds).isBetween(4.5, 8.0);
    } finally {
      release.countDown();
      for (var holder : holders) {
        holder.join();
      }
    }
    assertThat(orders.count("SELECT count(*) FROM shop_order")).isZero();
  }

  @Test
  @DisplayName("共通の門を 8 件で埋めると、確定は lock-timeout になる")
  void commonGateFull() throws Exception {
    orders.item("CG01", 10);
    orders.product("CGP", "CG01");
    var customer = orders.customer();
    var transactions = orders.app.get(Transactions.class);
    var release = new CountDownLatch(1);
    var inside = new CountDownLatch(8);
    var holders =
        hold(
            8,
            () ->
                transactions.runChangingStock(
                    Actor.staff("sato", true),
                    () -> {
                      inside.countDown();
                      try {
                        release.await(30, TimeUnit.SECONDS);
                      } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                      }
                      return Result.done(1);
                    }));
    assertThat(inside.await(10, TimeUnit.SECONDS)).isTrue();
    try {
      var result = ordering.confirmOrder(customer, request("CGP"));
      assertThat(result.isDone()).isFalse();
      assertThat(result.refusal().reason()).isEqualTo(OrderConfirmation.LOCK_TIMEOUT);
    } finally {
      release.countDown();
      for (var holder : holders) {
        holder.join();
      }
    }
    assertThat(orders.count("SELECT count(*) FROM shop_order")).isZero();
  }

  // ---- 全体 ----

  @Test
  @DisplayName("確定、状態の変更、商品の変更、U3 と U4 の変更を 10 本の流れで合計 200 件送っても、行き詰まりも途中までの変更もない")
  void mixedOperations() {
    for (var i = 0; i < 10; i++) {
      var code = "M%03d".formatted(i);
      orders.item(code, 200);
      orders.product("PM%03d".formatted(i), code);
    }
    orders.item("U4I", 1000);
    var customers = new ArrayList<Actor>();
    for (var i = 0; i < 10; i++) {
      customers.add(orders.customer());
    }
    // 状態を変える受注と、廃棄する入荷分。
    var seeded = new ArrayList<String>();
    for (var i = 0; i < 40; i++) {
      seeded.add(
          ordering
              .confirmOrder(customers.get(i % 10), request("PM%03d".formatted(i % 10)))
              .value()
              .order()
              .orderNumber());
    }
    var staff = Actor.staff("sato", true);
    var catalog = orders.app.get(Catalog.class);
    var planning = orders.app.get(StockPlanning.class);
    var purchasing = orders.app.get(Purchasing.class);
    var lots = planning.listLots("M000");

    var results =
        Together.run(
            10,
            flow -> {
              var done = new ArrayList<Object>();
              for (var n = 0; n < 20; n++) {
                var turn = (flow + n) % 5;
                try {
                  switch (turn) {
                    case 0, 1 ->
                        done.add(
                            ordering.confirmOrder(
                                customers.get(flow), request("PM%03d".formatted((flow + n) % 10))));
                    case 2 ->
                        done.add(
                            ordering.changeStatus(
                                staff, seeded.get((flow * 4 + n) % 40), "bundled", 1));
                    case 3 -> {
                      var product = catalog.findProduct("PM%03d".formatted(flow)).orElseThrow();
                      done.add(
                          catalog.changeProduct(
                              staff,
                              product.productCode(),
                              product.version(),
                              new ProductInput(
                                  product.name(),
                                  "説明 " + n,
                                  product.priceIncludingTax(),
                                  product.recipe().stream()
                                      .map(line ->
                                          new ProductInput.Line(line.itemCode(), line.quantity()))
                                      .toList())));
                    }
                    default -> {
                      if (n % 2 == 0 && !lots.isEmpty()) {
                        done.add(
                            planning.disposeLot(
                                staff, new Disposal(lots.getFirst().lotId(), 1, 1, key())));
                      } else {
                        done.add(
                            purchasing.record(
                                staff,
                                new NewPurchase(
                                    "U4I", 50, null, OrderCase.DELIVERY.plusDays(5), key())));
                      }
                    }
                  }
                } catch (RuntimeException e) {
                  done.add(e);
                }
              }
              return done;
            },
            Duration.ofMinutes(3));

    var all = results.stream().flatMap(one -> ((List<?>) one).stream()).toList();
    assertThat(all).hasSize(200);
    assertThat(all.stream().filter(RuntimeException.class::isInstance))
        .as("行き詰まりと予期しない失敗")
        .isEmpty();
    var timeouts =
        all.stream()
            .map(one -> (Result<?>) one)
            .filter(one ->
                !one.isDone() && one.refusal().reason().equals(OrderConfirmation.LOCK_TIMEOUT))
            .count();
    report("全体 200 件の lock-timeout", timeouts + " 件");
    // 途中までの変更がない: 受注、材料の写し、使用予定が、そろっている。
    assertThat(
            orders.count(
                "SELECT count(*) FROM shop_order o WHERE NOT EXISTS (SELECT 1 FROM shop_order_material m"
                    + " WHERE m.order_number = o.order_number) OR NOT EXISTS (SELECT 1 FROM planned_use p"
                    + " WHERE p.order_number = o.order_number)"))
        .isZero();
    assertThat(
            orders.count(
                "SELECT count(*) FROM (SELECT order_number FROM planned_use WHERE order_number ~ '^O[0-9]{6}$'"
                    + " EXCEPT SELECT order_number FROM shop_order) x"))
        .isZero();
    var accepted = ordering.acceptedTotals(OrderCase.TODAY);
    var planned =
        orders.app.get(StockPlanning.class).plannedUseTotals(OrderCase.TODAY).stream()
            .filter(total -> total.orderNumber().startsWith("O"))
            .toList();
    assertThat(
            accepted.stream()
                .map(total -> total.orderNumber() + ":" + total.rows() + ":" + total.quantity()))
        .containsExactlyInAnyOrderElementsOf(
            planned.stream()
                .map(total -> total.orderNumber() + ":" + total.rows() + ":" + total.quantity())
                .toList());
  }

  @Test
  @DisplayName("担当者のログイン 2 件、確定 6 件、暦 6 件を同時に動かしても、読み取りは接続待ち 5 秒以内に通る")
  void mixedReads() {
    orders.item("RD01", 100);
    orders.product("RDP", "RD01");
    var customers = new ArrayList<Actor>();
    for (var i = 0; i < 6; i++) {
      customers.add(orders.customer());
    }
    var calendar = orders.app.get(CalendarService.class);

    var begun = System.nanoTime();
    var results =
        Together.run(
            14,
            flow -> {
              try {
                if (flow < 2) {
                  return orders
                      .app
                      .get(bouquet.accounts.Accounts.class)
                      .logIn("nobody-" + flow, new bouquet.shared.Secret("まちがいのパスワード 123456"));
                }
                if (flow < 8) {
                  return ordering.confirmOrder(customers.get(flow - 2), request("RDP"));
                }
                return calendar.getCalendar("RDP");
              } catch (BusyException e) {
                return e;
              }
            },
            Duration.ofSeconds(60));

    var seconds = Duration.ofNanos(System.nanoTime() - begun).toMillis() / 1000.0;
    report("ログイン 2、確定 6、暦 6 を同時に動かした秒", seconds);
    assertThat(results.stream().filter(RuntimeException.class::isInstance)).isEmpty();
    assertThat(seconds).isLessThan(10.0);
    assertThat(orders.count("SELECT count(*) FROM shop_order")).isEqualTo(6);
  }
}
