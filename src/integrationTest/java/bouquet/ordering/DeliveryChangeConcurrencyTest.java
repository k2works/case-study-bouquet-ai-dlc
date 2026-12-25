package bouquet.ordering;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.shared.Actor;
import bouquet.shared.Refusal;
import bouquet.shared.Result;
import bouquet.shared.database.Transactions;
import bouquet.testing.Fixtures;
import bouquet.testing.TestDatabase;
import bouquet.testing.Together;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u6")
@DisplayName("届け日の変更と取り消しの同時の動き、門、押さえる順（NFR7.24 から NFR7.29、BR37.2、BR37.3）")
class DeliveryChangeConcurrencyTest {
  private static final Actor STAFF = Actor.staff("sato", false);
  private static final LocalDate LATER = LocalDate.parse("2026-04-06");
  private static final LocalDate EARLY = LocalDate.parse("2026-04-03");

  private static OrderCase orders;
  private static Ordering ordering;

  @BeforeAll
  static void start() {
    orders = new OrderCase(TestDatabase.migrated());
    ordering = orders.app.get(Ordering.class);
  }

  @AfterAll
  static void stop() {
    orders.close();
  }

  @BeforeEach
  void prepare() {
    orders.clear();
    orders.item("BA001", 10);
    orders.item("BA002", 10);
    orders.product("PR1", "BA001", "BA002");
    Fixtures.staff(orders.owner(), "sato", "佐藤", false);
  }

  private Order acceptedFor(LocalDate delivery) {
    var request = OrderCase.request(UUID.randomUUID().toString(), "PR1", delivery);
    return ordering.confirmOrder(orders.customer(), request).value().order();
  }

  private static String reasonOf(Object result) {
    var done = (Result<?>) result;
    return done.isDone() ? "done" : done.refusal().reason();
  }

  // ---- 同じ受注の競合 ----

  @Test
  @DisplayName("同じ受注への、同じ版の 50 件の変更は、成功 1 で、残りは changed-by-other。履歴は 1 行")
  void sameVersionFifty() {
    var order = acceptedFor(LATER);

    var results =
        Together.run(
            50,
            i ->
                ordering.changeDeliveryDate(
                    STAFF,
                    order.orderNumber(),
                    LocalDate.parse("2026-04-0" + (3 + i % 3)).plusDays(i % 2 == 0 ? 0 : 7),
                    order.version()),
            Duration.ofMinutes(2));

    var reasons = results.stream().map(DeliveryChangeConcurrencyTest::reasonOf).toList();
    assertThat(reasons.stream().filter("done"::equals)).hasSize(1);
    assertThat(reasons.stream().filter(reason -> !reason.equals("done")))
        .allMatch(reason -> reason.equals(Refusal.CHANGED_BY_OTHER));
    assertThat(orders.count("SELECT count(*) FROM order_delivery_change")).isEqualTo(1);
    assertThat(ordering.deliveryChangeGaps()).isEmpty();
  }

  @Test
  @DisplayName("変更と取り消しが同時に来ても、行き詰まらず、どちらか 1 つだけが成功し、使用予定と状態がそろう")
  void changeRacesCancel() {
    for (var round = 0; round < 5; round++) {
      orders.clear();
      orders.item("BA001", 10);
      orders.item("BA002", 10);
      orders.product("PR1", "BA001", "BA002");
      var order = acceptedFor(LATER);

      var results =
          Together.run(
              2,
              i ->
                  i == 0
                      ? ordering.changeDeliveryDate(
                          STAFF, order.orderNumber(), EARLY.plusDays(2), order.version())
                      : ordering.cancelOrder(STAFF, order.orderNumber(), order.version()));

      assertThat(results).noneMatch(Throwable.class::isInstance);
      var reasons = results.stream().map(DeliveryChangeConcurrencyTest::reasonOf).toList();
      assertThat(reasons.stream().filter("done"::equals)).hasSize(1);
      assertThat(reasons).doesNotContain("lock-timeout");
      var status = ordering.getOrder(STAFF, order.orderNumber()).value().status();
      assertThat(orders.count("SELECT count(*) FROM planned_use"))
          .isEqualTo(status.equals("cancelled") ? 0 : 2);
    }
  }

  @Test
  @DisplayName("別の受注の変更 10 件の並行は、すべて成功し、lock-timeout も行き詰まりも 0 件")
  void tenDifferentOrders() {
    var numbers = new ArrayList<Order>();
    for (var i = 0; i < 10; i++) {
      numbers.add(acceptedFor(LATER));
    }

    var results =
        Together.run(
            10,
            i ->
                ordering.changeDeliveryDate(
                    STAFF,
                    numbers.get(i).orderNumber(),
                    LocalDate.parse("2026-04-07"),
                    numbers.get(i).version()),
            Duration.ofMinutes(1));

    assertThat(results).noneMatch(Throwable.class::isInstance);
    assertThat(results.stream().map(DeliveryChangeConcurrencyTest::reasonOf)).containsOnly("done");
    assertThat(orders.count("SELECT count(*) FROM order_delivery_change")).isEqualTo(10);
  }

  @Test
  @DisplayName("最後の 1 個分を 2 つの変更が争っても、成功は 1 つだけで、残りは materials-not-available")
  void lastUnit() {
    var first = acceptedFor(LATER);
    var second = acceptedFor(LATER);
    // 発注が間に合わない出荷日（今日 + 1 日）に使える本数を 1 本分だけにする。
    orders.owner().sql("UPDATE stock_lot SET remaining_quantity = 1").update();
    orders.owner().sql("UPDATE stock_lot SET expiry_date = '2026-04-10'").update();

    var results =
        Together.run(
            2,
            i ->
                ordering.changeDeliveryDate(
                    STAFF,
                    (i == 0 ? first : second).orderNumber(),
                    EARLY,
                    (i == 0 ? first : second).version()));

    var reasons = results.stream().map(DeliveryChangeConcurrencyTest::reasonOf).toList();
    assertThat(reasons).containsExactlyInAnyOrder("done", "materials-not-available");
  }

  // ---- 押さえる順 ----

  @Test
  @DisplayName("単品の押さえを待つ間に使用予定の単品が変わると、内部の失敗（lock-timeout ではない）で、全部が戻る")
  void itemSetChangesWhileWaiting() throws Exception {
    var order = acceptedFor(LATER);
    orders.item("BA003", 10);
    var owner = orders.database.owner();
    try (var holder =
        DriverManager.getConnection(orders.database.url(), owner.username(), owner.password())) {
      holder.setAutoCommit(false);
      try (var statement = holder.createStatement()) {
        statement.execute(
            "SELECT 1 FROM item WHERE item_code IN ('BA001', 'BA002') ORDER BY item_code FOR UPDATE");
        var changing =
            CompletableFuture.supplyAsync(() -> {
              try {
                return ordering.changeDeliveryDate(
                    STAFF, order.orderNumber(), EARLY.plusDays(2), order.version());
              } catch (RuntimeException e) {
                return e;
              }
            });
        waitUntilBlocked();
        statement.execute(
            "UPDATE planned_use SET item_code = 'BA003' WHERE item_code = 'BA002'"
                + " AND order_number = '"
                + order.orderNumber()
                + "'");
        holder.commit();
        var outcome = changing.get(30, TimeUnit.SECONDS);
        assertThat(outcome).isInstanceOf(IllegalStateException.class);
      }
    } catch (SQLException e) {
      throw new AssertionError(e);
    }
    assertThat(orders.count("SELECT count(*) FROM order_delivery_change")).isZero();
    assertThat(orders.count("SELECT count(*) FROM operation_entry")).isZero();
    assertThat(
            orders.count(
                "SELECT count(*) FROM shop_order WHERE delivery_date = '2026-04-06'"
                    + " AND version = 1"))
        .isEqualTo(1);
  }

  @Test
  @DisplayName("単品の行が押さえられている間、変更は受注の行を押さえない（単品が先、受注が後）")
  void itemsAreLockedBeforeTheOrder() throws Exception {
    var order = acceptedFor(LATER);
    var owner = orders.database.owner();
    try (var holder =
        DriverManager.getConnection(orders.database.url(), owner.username(), owner.password())) {
      holder.setAutoCommit(false);
      try (var statement = holder.createStatement()) {
        statement.execute("SELECT 1 FROM item WHERE item_code = 'BA001' FOR UPDATE");
        var changing =
            CompletableFuture.supplyAsync(() ->
                ordering.changeDeliveryDate(
                    STAFF, order.orderNumber(), EARLY.plusDays(2), order.version()));
        waitUntilBlocked();
        // 変更は単品で待っているので、受注の行はまだ誰にも押さえられていない。
        statement.execute(
            "SELECT 1 FROM shop_order WHERE order_number = '"
                + order.orderNumber()
                + "' FOR UPDATE NOWAIT");
        holder.rollback();
        assertThat(changing.get(30, TimeUnit.SECONDS).isDone()).isTrue();
      }
    } catch (SQLException e) {
      throw new AssertionError(e);
    }
  }

  // ---- 門 ----

  @Test
  @DisplayName("確定の門（6 席）を埋めても、変更と取り消しは共通の門で 5 秒以内に通る")
  void orderGateDoesNotBlockChanges() throws Exception {
    var order = acceptedFor(LATER);
    var gate = orders.app.get(OrderGate.class);
    var release = new CountDownLatch(1);
    var inside = new CountDownLatch(6);
    var holders = holdGate(6, inside, release, gate::run);
    assertThat(inside.await(10, TimeUnit.SECONDS)).isTrue();
    try {
      var begun = System.nanoTime();
      var changed =
          ordering.changeDeliveryDate(
              STAFF, order.orderNumber(), EARLY.plusDays(2), order.version());
      var cancelled = ordering.cancelOrder(STAFF, order.orderNumber(), changed.value().version());
      assertThat(cancelled.isDone()).isTrue();
      assertThat(Duration.ofNanos(System.nanoTime() - begun)).isLessThan(Duration.ofSeconds(5));
    } finally {
      release.countDown();
      for (var holder : holders) {
        holder.join();
      }
    }
  }

  @Test
  @DisplayName("共通の門（8 席）が埋まると、変更も取り消しも 5 秒待って lock-timeout（原因 gate）になり、何も変わらない")
  void commonGateFull() throws Exception {
    var order = acceptedFor(LATER);
    var transactions = orders.app.get(Transactions.class);
    var release = new CountDownLatch(1);
    var inside = new CountDownLatch(8);
    var holders =
        holdGate(
            8,
            inside,
            release,
            work ->
                transactions.runChangingStock(
                    Actor.staff("sato", true), () -> Result.done(work.get())));
    assertThat(inside.await(10, TimeUnit.SECONDS)).isTrue();
    try {
      var begun = System.nanoTime();
      var changed =
          ordering.changeDeliveryDate(
              STAFF, order.orderNumber(), EARLY.plusDays(2), order.version());
      var seconds = Duration.ofNanos(System.nanoTime() - begun).toMillis() / 1000.0;
      var cancelled = ordering.cancelOrder(STAFF, order.orderNumber(), order.version());

      assertThat(changed.refusal().reason()).isEqualTo("lock-timeout");
      assertThat(changed.refusal().details()).isEqualTo("gate");
      assertThat(cancelled.refusal().reason()).isEqualTo("lock-timeout");
      assertThat(seconds).isBetween(4.5, 8.0);
    } finally {
      release.countDown();
      for (var holder : holders) {
        holder.join();
      }
    }
    assertThat(ordering.getOrder(STAFF, order.orderNumber()).value()).isEqualTo(order);
  }

  @Test
  @DisplayName("暦の門（6 席）が埋まると、確かめは 3 秒待って lock-timeout になる")
  void calendarGateFull() throws Exception {
    var order = acceptedFor(LATER);
    var gate = orders.app.get(CalendarGate.class);
    var release = new CountDownLatch(1);
    var inside = new CountDownLatch(6);
    var holders = holdGate(6, inside, release, gate::run);
    assertThat(inside.await(10, TimeUnit.SECONDS)).isTrue();
    try {
      var begun = System.nanoTime();
      var checked = ordering.checkDeliveryChange(STAFF, order.orderNumber(), EARLY);
      var seconds = Duration.ofNanos(System.nanoTime() - begun).toMillis() / 1000.0;

      assertThat(checked.refusal().reason()).isEqualTo("lock-timeout");
      assertThat(checked.refusal().details()).isEqualTo("gate");
      assertThat(seconds).isBetween(2.5, 6.0);
    } finally {
      release.countDown();
      for (var holder : holders) {
        holder.join();
      }
    }
  }

  /** 席を持ったまま待つ仕事を count 件動かす。 */
  private static List<Thread> holdGate(
      int count,
      CountDownLatch inside,
      CountDownLatch release,
      java.util.function.Consumer<java.util.function.Supplier<Integer>> gate) {
    var threads = new ArrayList<Thread>();
    for (var i = 0; i < count; i++) {
      threads.add(
          Thread.ofPlatform()
              .start(() ->
                  gate.accept(() -> {
                    inside.countDown();
                    try {
                      release.await(30, TimeUnit.SECONDS);
                    } catch (InterruptedException e) {
                      Thread.currentThread().interrupt();
                    }
                    return 0;
                  })));
    }
    return threads;
  }

  private static void waitUntilBlocked() throws InterruptedException {
    for (var i = 0; i < 100; i++) {
      var waiting =
          orders
              .owner()
              .sql(
                  "SELECT count(*) FROM pg_stat_activity WHERE wait_event_type = 'Lock'"
                      + " AND datname = current_database()")
              .query(Integer.class)
              .single();
      if (waiting > 0) {
        return;
      }
      Thread.sleep(100);
    }
    throw new AssertionError("変更が単品の押さえで待っていません");
  }
}
