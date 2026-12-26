package bouquet.ordering;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.shared.Actor;
import bouquet.shared.Refusal;
import bouquet.shared.Result;
import bouquet.shared.database.Transactions;
import bouquet.testing.Fixtures;
import bouquet.testing.TestDatabase;
import bouquet.testing.Together;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u7")
@DisplayName("結束と出荷の同時の動きと門（NFR7.32、NFR7.34、NFR7.35、NFR7.36）")
class BundlingConcurrencyTest {
  private static final Actor STAFF = Actor.staff("sato", false);
  private static final String SHIP_DAY = "2026-04-02T00:15:00Z";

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

  private Order accepted() {
    var request = OrderCase.request(UUID.randomUUID().toString(), "PR1", OrderCase.DELIVERY);
    return ordering.confirmOrder(orders.customer(), request).value().order();
  }

  private static BundlingTarget target(Order order) {
    return new BundlingTarget(order.orderNumber(), order.version());
  }

  private static String reasonOf(Object result) {
    var done = (Result<?>) result;
    return done.isDone() ? "done" : done.refusal().reason();
  }

  // ---- 同じ受注の競合 ----

  @Test
  @DisplayName("同じ受注を同時に結束しても、成功は 1 つで、在庫は 1 回分だけ減る")
  void sameOrderTwenty() {
    var order = accepted();
    orders.clock.set(SHIP_DAY);

    var results =
        Together.run(
            20, i -> ordering.bundleOrders(STAFF, List.of(target(order))), Duration.ofMinutes(2));

    var reasons = results.stream().map(BundlingConcurrencyTest::reasonOf).toList();
    assertThat(reasons.stream().filter("done"::equals)).hasSize(1);
    assertThat(reasons.stream().filter(reason -> !reason.equals("done")))
        .allMatch(
            reason -> reason.equals(Refusal.CHANGED_BY_OTHER) || reason.equals("lock-timeout"));
    assertThat(orders.count("SELECT remaining_quantity FROM stock_lot WHERE lot_id = 'L-BA001'"))
        .isEqualTo(9);
    assertThat(orders.count("SELECT count(*) FROM stock_change WHERE kind = 'bundled'"))
        .isEqualTo(2);
    assertThat(ordering.bundlingGaps()).isEmpty();
  }

  @Test
  @DisplayName("結束、出荷、出荷できず、別の受注の結束を同時に動かしても、行き詰まらず、整合する")
  void mixedOperationsDoNotDeadlock() {
    for (var round = 0; round < 3; round++) {
      orders.clear();
      orders.item("BA001", 50);
      orders.item("BA002", 50);
      orders.product("PR1", "BA001", "BA002");
      var made = new ArrayList<Order>();
      for (var i = 0; i < 6; i++) {
        made.add(accepted());
      }
      orders.clock.set(SHIP_DAY);
      var first = ordering.bundleOrders(STAFF, List.of(target(made.get(0)))).value().getFirst();

      var results =
          Together.run(
              6,
              i ->
                  switch (i) {
                    case 0 -> ordering.shipOrders(STAFF, List.of(target(first)));
                    case 1 ->
                        ordering.markCouldNotShip(
                            STAFF, made.get(1).orderNumber(), made.get(1).version());
                    case 2 -> ordering.bundleOrders(STAFF, List.of(target(made.get(2))));
                    case 3 -> ordering.bundleOrders(STAFF, List.of(target(made.get(3))));
                    case 4 ->
                        ordering.markCouldNotShip(
                            STAFF, made.get(2).orderNumber(), made.get(2).version());
                    default ->
                        ordering.getBundlingInstruction(
                            STAFF, java.time.LocalDate.parse("2026-04-02"));
                  },
              Duration.ofMinutes(2));

      assertThat(results).hasSize(6);
      assertThat(
              results.stream()
                  .map(BundlingConcurrencyTest::reasonOf)
                  .filter(reason -> reason.equals("lock-timeout")))
          .as("通常の場合の lock-timeout は 0")
          .isEmpty();
      assertThat(ordering.bundlingGaps()).isEmpty();
      assertThat(
              orders.count(
                  "SELECT count(*) FROM pg_stat_activity WHERE state = 'idle in transaction'"
                      + " AND datname = current_database()"))
          .isZero();
    }
  }

  @Test
  @DisplayName("結束、出荷できず、確定、届け日の変更、取り消し、結束指示を同時に動かしても、行き詰まらず、lock-timeout は 0（U5、U6 との混ぜ）")
  void mixedWithConfirmationAndChanges() {
    var later = java.time.LocalDate.parse("2026-04-06");
    for (var round = 0; round < 3; round++) {
      orders.clear();
      orders.item("BA001", 80);
      orders.item("BA002", 80);
      orders.product("PR1", "BA001", "BA002");
      var made = new ArrayList<Order>();
      for (var i = 0; i < 3; i++) {
        made.add(accepted());
      }
      var movable = new ArrayList<Order>();
      for (var i = 0; i < 2; i++) {
        movable.add(
            ordering
                .confirmOrder(
                    orders.customer(),
                    OrderCase.request(UUID.randomUUID().toString(), "PR1", later))
                .value()
                .order());
      }
      orders.clock.set(SHIP_DAY);

      var results =
          Together.run(
              6,
              i ->
                  switch (i) {
                    case 0 -> ordering.bundleOrders(STAFF, List.of(target(made.get(0))));
                    case 1 ->
                        ordering.markCouldNotShip(
                            STAFF, made.get(1).orderNumber(), made.get(1).version());
                    case 2 ->
                        ordering.cancelOrder(
                            STAFF, movable.get(0).orderNumber(), movable.get(0).version());
                    case 3 ->
                        ordering.changeDeliveryDate(
                            STAFF,
                            movable.get(1).orderNumber(),
                            later.plusDays(1),
                            movable.get(1).version());
                    case 4 ->
                        ordering.confirmOrder(
                            orders.customer(),
                            OrderCase.request(UUID.randomUUID().toString(), "PR1", later));
                    default ->
                        ordering.getBundlingInstruction(
                            STAFF, java.time.LocalDate.parse("2026-04-02"));
                  },
              Duration.ofMinutes(2));

      assertThat(results).hasSize(6);
      assertThat(
              results.stream()
                  .map(BundlingConcurrencyTest::reasonOf)
                  .filter(reason -> reason.equals("lock-timeout")))
          .as("通常の場合の lock-timeout は 0")
          .isEmpty();
      assertThat(ordering.bundlingGaps()).isEmpty();
      assertThat(ordering.deliveryChangeGaps()).isEmpty();
    }
  }

  // ---- 門 ----

  @Test
  @DisplayName("共通の門（8 席）が埋まると、結束と出荷できずは 5 秒待って lock-timeout（原因 gate）になり、何も変わらない")
  void commonGateFull() throws Exception {
    var made = accepted();
    orders.clock.set(SHIP_DAY);
    var transactions = orders.app.get(Transactions.class);
    var release = new CountDownLatch(1);
    var inside = new CountDownLatch(8);
    var holders =
        hold(
            8,
            inside,
            release,
            work ->
                transactions.runChangingStock(
                    Actor.staff("sato", true), () -> Result.done(work.get())));
    assertThat(inside.await(10, TimeUnit.SECONDS)).isTrue();
    try {
      var begun = System.nanoTime();
      var bundled = ordering.bundleOrders(STAFF, List.of(target(made)));
      var seconds = Duration.ofNanos(System.nanoTime() - begun).toMillis() / 1000.0;
      var couldNot = ordering.markCouldNotShip(STAFF, made.orderNumber(), made.version());

      assertThat(bundled.refusal().reason()).isEqualTo("lock-timeout");
      assertThat(bundled.refusal().details()).isEqualTo("gate");
      assertThat(couldNot.refusal().reason()).isEqualTo("lock-timeout");
      assertThat(seconds).isBetween(4.5, 12.0);
    } finally {
      release.countDown();
      for (var holder : holders) {
        holder.join();
      }
    }
    assertThat(ordering.getOrder(STAFF, made.orderNumber()).value()).isEqualTo(made);
  }

  @Test
  @DisplayName("結束の列で待つ結束は、共通の門の席を持たない（7 席が埋まり、列の待ちが 1 つあっても、出荷できずは通る）")
  void waitingBundleHoldsNoCommonGateSeat() throws Exception {
    var made = accepted();
    var other = accepted();
    orders.clock.set(SHIP_DAY);
    var transactions = orders.app.get(Transactions.class);
    var lane = orders.app.get(BundlingLane.class);
    var release = new CountDownLatch(1);
    var laneInside = new CountDownLatch(1);
    var gateInside = new CountDownLatch(7);
    var laneHolders = hold(1, laneInside, release, lane::run);
    assertThat(laneInside.await(10, TimeUnit.SECONDS)).isTrue();
    var gateHolders =
        hold(
            7,
            gateInside,
            release,
            work ->
                transactions.runChangingStock(
                    Actor.staff("sato", true), () -> Result.done(work.get())));
    assertThat(gateInside.await(10, TimeUnit.SECONDS)).isTrue();
    var waiting =
        java.util.concurrent.CompletableFuture.supplyAsync(
            () -> ordering.bundleOrders(STAFF, List.of(target(made))));
    try {
      Thread.sleep(1000);
      var begun = System.nanoTime();
      var couldNot = ordering.markCouldNotShip(STAFF, other.orderNumber(), other.version());
      var seconds = Duration.ofNanos(System.nanoTime() - begun).toMillis() / 1000.0;

      assertThat(couldNot.isDone()).isTrue();
      assertThat(seconds).isLessThan(3.0);
    } finally {
      release.countDown();
      for (var holder : laneHolders) {
        holder.join();
      }
      for (var holder : gateHolders) {
        holder.join();
      }
      waiting.get(30, TimeUnit.SECONDS);
    }
  }

  @Test
  @DisplayName("結束の列（1 席）が埋まると、待った結束は 5 秒で lock-timeout。出荷は通る")
  void bundlingLaneFull() throws Exception {
    var made = accepted();
    orders.clock.set(SHIP_DAY);
    var lane = orders.app.get(BundlingLane.class);
    var release = new CountDownLatch(1);
    var inside = new CountDownLatch(1);
    var holders = hold(1, inside, release, lane::run);
    assertThat(inside.await(10, TimeUnit.SECONDS)).isTrue();
    try {
      var begun = System.nanoTime();
      var bundled = ordering.bundleOrders(STAFF, List.of(target(made)));
      var seconds = Duration.ofNanos(System.nanoTime() - begun).toMillis() / 1000.0;

      assertThat(bundled.refusal().reason()).isEqualTo("lock-timeout");
      assertThat(bundled.refusal().details()).isEqualTo("gate");
      assertThat(seconds).isBetween(4.5, 8.0);
      assertThat(
              ordering.listBundledOrders(STAFF, java.time.LocalDate.parse("2026-04-02")).isDone())
          .isTrue();
    } finally {
      release.countDown();
      for (var holder : holders) {
        holder.join();
      }
    }
  }

  @Test
  @DisplayName("StaffReadGate（2 席）が埋まると、結束指示、出荷の区切り、月ごと、S2 の読み取りは 3 秒で lock-timeout")
  void staffReadGateFull() throws Exception {
    accepted();
    orders.clock.set(SHIP_DAY);
    var gate = orders.app.get(StaffReadGate.class);
    var release = new CountDownLatch(1);
    var inside = new CountDownLatch(2);
    var holders = hold(2, inside, release, gate::run);
    assertThat(inside.await(10, TimeUnit.SECONDS)).isTrue();
    try {
      var day = java.time.LocalDate.parse("2026-04-02");
      var begun = System.nanoTime();
      var instruction = ordering.getBundlingInstruction(STAFF, day);
      var seconds = Duration.ofNanos(System.nanoTime() - begun).toMillis() / 1000.0;

      assertThat(instruction.refusal().reason()).isEqualTo("lock-timeout");
      assertThat(seconds).isBetween(2.5, 6.0);
      assertThat(ordering.listBundledOrders(STAFF, day).refusal().reason())
          .isEqualTo("lock-timeout");
      assertThat(ordering.countCouldNotShipByMonth(STAFF, null, null).refusal().reason())
          .isEqualTo("lock-timeout");
    } finally {
      release.countDown();
      for (var holder : holders) {
        holder.join();
      }
    }
  }

  @Test
  @DisplayName("確定専用の門（6 席）を埋めても、結束は通る")
  void orderGateDoesNotBlockBundling() throws Exception {
    var made = accepted();
    orders.clock.set(SHIP_DAY);
    var gate = orders.app.get(OrderGate.class);
    var release = new CountDownLatch(1);
    var inside = new CountDownLatch(6);
    var holders = hold(6, inside, release, gate::run);
    assertThat(inside.await(10, TimeUnit.SECONDS)).isTrue();
    try {
      assertThat(ordering.bundleOrders(STAFF, List.of(target(made))).isDone()).isTrue();
    } finally {
      release.countDown();
      for (var holder : holders) {
        holder.join();
      }
    }
  }

  @Test
  @DisplayName("単品の行が押さえられている間、結束は受注の行を押さえずに待ち（単品が先、受注が後）、待ちきれると lock-timeout（原因 lock）で何も変えない")
  void itemsAreLockedBeforeOrdersAndWaitTimesOut() throws Exception {
    var made = accepted();
    var second = accepted();
    orders.clock.set(SHIP_DAY);
    var before =
        orders.count(
            "SELECT (SELECT count(*) FROM stock_change) + (SELECT count(*) FROM shop_order WHERE status = 'accepted')");
    var owner = orders.database.owner();
    try (var holder =
        java.sql.DriverManager.getConnection(
            orders.database.url(), owner.username(), owner.password())) {
      holder.setAutoCommit(false);
      try (var statement = holder.createStatement()) {
        statement.execute("SELECT 1 FROM item WHERE item_code = 'BA001' FOR UPDATE");
        var bundling =
            java.util.concurrent.CompletableFuture.supplyAsync(
                () -> ordering.bundleOrders(STAFF, List.of(target(made))));
        Thread.sleep(1000);
        // 結束は単品で待っているので、受注の行はまだ誰にも押さえられていない。
        statement.execute(
            "SELECT 1 FROM shop_order WHERE order_number = '"
                + made.orderNumber()
                + "' FOR UPDATE NOWAIT");
        holder.rollback();
        var result = bundling.get(30, TimeUnit.SECONDS);
        // 押さえが外れたので、待ちきれる前に通る。
        assertThat(result.isDone()).isTrue();
      }
    }
    assertThat(before).isPositive();

    try (var holder =
        java.sql.DriverManager.getConnection(
            orders.database.url(), owner.username(), owner.password())) {
      holder.setAutoCommit(false);
      try (var statement = holder.createStatement()) {
        statement.execute("SELECT 1 FROM item WHERE item_code = 'BA001' FOR UPDATE");
        var begun = System.nanoTime();
        var result = ordering.bundleOrders(STAFF, List.of(target(second)));
        var seconds = Duration.ofNanos(System.nanoTime() - begun).toMillis() / 1000.0;

        assertThat(result.refusal().reason()).isEqualTo("lock-timeout");
        assertThat(result.refusal().details()).isEqualTo("lock");
        assertThat(seconds).isBetween(4.5, 9.0);
        holder.rollback();
      }
    }
    assertThat(
            orders.count(
                "SELECT count(*) FROM shop_order WHERE status = 'accepted' AND order_number = '"
                    + second.orderNumber()
                    + "'"))
        .isEqualTo(1);
  }

  @Test
  @DisplayName("暦の門（6 席）が埋まると、今日の結束指示は 3 秒待って lock-timeout。今日以外の指示と結束は通る")
  void calendarGateFull() throws Exception {
    var made = accepted();
    orders.clock.set(SHIP_DAY);
    var gate = orders.app.get(CalendarGate.class);
    var release = new CountDownLatch(1);
    var inside = new CountDownLatch(6);
    var holders = hold(6, inside, release, gate::run);
    assertThat(inside.await(10, TimeUnit.SECONDS)).isTrue();
    try {
      var begun = System.nanoTime();
      var today = ordering.getBundlingInstruction(STAFF, java.time.LocalDate.parse("2026-04-02"));
      var seconds = Duration.ofNanos(System.nanoTime() - begun).toMillis() / 1000.0;

      assertThat(today.refusal().reason()).isEqualTo("lock-timeout");
      assertThat(today.refusal().details()).isEqualTo("gate");
      assertThat(seconds).isBetween(2.5, 6.0);
      assertThat(
              ordering
                  .getBundlingInstruction(STAFF, java.time.LocalDate.parse("2026-04-09"))
                  .isDone())
          .isTrue();
      assertThat(ordering.bundleOrders(STAFF, List.of(target(made))).isDone()).isTrue();
    } finally {
      release.countDown();
      for (var holder : holders) {
        holder.join();
      }
    }
  }

  @Test
  @DisplayName("S2 の読み取りは席を 1 つだけ取る（2 席のうち 1 席が埋まっていても通る）。2 秒の結果は共有される")
  void shipmentSummaryTakesOneSeat() throws Exception {
    accepted();
    orders.clock.set(SHIP_DAY);
    var gate = orders.app.get(StaffReadGate.class);
    var release = new CountDownLatch(1);
    var inside = new CountDownLatch(1);
    var holders = hold(1, inside, release, gate::run);
    assertThat(inside.await(10, TimeUnit.SECONDS)).isTrue();
    try {
      var results = new java.util.concurrent.CopyOnWriteArrayList<Object>();
      var threads = new ArrayList<Thread>();
      for (var i = 0; i < 4; i++) {
        threads.add(
            Thread.ofPlatform()
                .start(() -> {
                  try {
                    results.add(ordering.readShipmentSummary());
                  } catch (RuntimeException e) {
                    results.add(e);
                  }
                }));
      }
      for (var thread : threads) {
        thread.join();
      }

      assertThat(results).hasSize(4).allMatch(r -> r instanceof ShipmentSummary);
      assertThat(results.stream().distinct().count()).as("同じ結果を共有する").isEqualTo(1);
    } finally {
      release.countDown();
      for (var holder : holders) {
        holder.join();
      }
    }
  }

  @Test
  @DisplayName("読んだ後に受付済みが増えると、戻して changed-by-other（読み直しの案内つき）にし、何も変えない")
  void refusesWhenAcceptedSetGrew() throws Exception {
    var made = accepted();
    var late = accepted();
    orders.clock.set(SHIP_DAY);
    orders
        .owner()
        .sql("UPDATE shop_order SET status = 'cancelled' WHERE order_number = :n")
        .param("n", late.orderNumber())
        .update();
    var lane = orders.app.get(BundlingLane.class);
    var release = new CountDownLatch(1);
    var inside = new CountDownLatch(1);
    var holders = hold(1, inside, release, lane::run);
    assertThat(inside.await(10, TimeUnit.SECONDS)).isTrue();
    var answer = new java.util.concurrent.atomic.AtomicReference<Result<List<Order>>>();
    var waiting =
        Thread.ofPlatform()
            .start(() -> answer.set(ordering.bundleOrders(STAFF, List.of(target(made)))));
    try {
      Thread.sleep(1000);
      orders
          .owner()
          .sql("UPDATE shop_order SET status = 'accepted' WHERE order_number = :n")
          .param("n", late.orderNumber())
          .update();
    } finally {
      release.countDown();
      for (var holder : holders) {
        holder.join();
      }
      waiting.join();
    }

    assertThat(answer.get().refusal().reason()).isEqualTo("changed-by-other");
    assertThat(answer.get().refusal().details().toString())
        .contains("受付済みの受注が増えました。指示を読み直して、もう一度お試しください。");
    assertThat(orders.count("SELECT count(*) FROM shop_order WHERE status = 'bundled'")).isZero();
    assertThat(orders.count("SELECT count(*) FROM stock_change WHERE kind = 'bundled'")).isZero();
  }

  private static List<Thread> hold(
      int count, CountDownLatch inside, CountDownLatch release, Consumer<Supplier<Integer>> gate) {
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
}
