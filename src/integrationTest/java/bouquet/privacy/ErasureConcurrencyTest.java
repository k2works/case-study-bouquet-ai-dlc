package bouquet.privacy;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.privacy.ErasureProbe.Point;
import bouquet.shared.Actor;
import bouquet.shared.Result;
import bouquet.shared.database.Transactions;
import bouquet.testing.Together;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u8")
@DisplayName("消す求めの同時の操作、門と接続、押さえる順（BR46.5。NFR7.43、NFR7.47、NFR2.33、NFR1.52、NFR7.35）")
class ErasureConcurrencyTest {
  private static PrivacyCase privacy;
  private static ErasureService service;

  @BeforeAll
  static void start() {
    privacy = new PrivacyCase();
    service = privacy.app.get(ErasureService.class);
  }

  @AfterAll
  static void stop() {
    privacy.close();
  }

  @BeforeEach
  void prepare() {
    privacy.clear();
  }

  @AfterEach
  void noLeak() {
    privacy.assertNoLeak();
  }

  private static ErasureOutcome.Kind kindOf(Object result) {
    assertThat(result).isInstanceOf(Result.Done.class);
    return ((ErasureOutcome) ((Result.Done<?>) result).value()).result();
  }

  @Test
  @DisplayName("同じ得意先に 2 人が同時に消す（100 回）。1 つだけが進み、後の人は already-erased か in-progress")
  void twoAtOnceOnTheSameCustomer() {
    for (var round = 0; round < 100; round++) {
      var customer = privacy.customer();
      privacy.order(
          "O%06d".formatted(round + 1), customer, "shipped", PrivacyCase.TODAY.minusDays(3));

      var results = Together.run(2, i -> service.erase(PrivacyCase.STAFF, customer, null));

      var kinds = results.stream().map(ErasureConcurrencyTest::kindOf).toList();
      assertThat(kinds.stream().filter(kind -> kind == ErasureOutcome.Kind.COMPLETED).count())
          .as("round %d: %s", round, kinds)
          .isEqualTo(1);
      assertThat(kinds)
          .filteredOn(kind -> kind != ErasureOutcome.Kind.COMPLETED)
          .allMatch(kind ->
              kind == ErasureOutcome.Kind.ALREADY_ERASED
                  || kind == ErasureOutcome.Kind.IN_PROGRESS);
      assertThat(
              privacy.count(
                  "SELECT count(*) FROM customer WHERE customer_id = '"
                      + customer
                      + "' AND anonymized_at IS NOT NULL"))
          .isEqualTo(1);
      assertThat(
              privacy.count(
                  "SELECT count(*) FROM operation_entry WHERE operation_kind = 'customer.erasure-completed' AND customer_id = '"
                      + customer
                      + "'"))
          .isEqualTo(1);
    }
  }

  /** 同時の数を数える製品の外の見張り。手順に入ってから出るまで（門の中）を数える。 */
  private static final class Occupancy extends ErasureProbe {
    private final AtomicInteger inside = new AtomicInteger();
    private final AtomicInteger maximum = new AtomicInteger();
    private final long holdMillis;

    Occupancy(long holdMillis) {
      this.holdMillis = holdMillis;
    }

    @Override
    void reached(Point point) {
      if (point == Point.P1_REQUEST_RECORDED) {
        var now = inside.incrementAndGet();
        maximum.accumulateAndGet(now, Math::max);
        try {
          Thread.sleep(holdMillis);
        } catch (InterruptedException e) {
          Thread.currentThread().interrupt();
        }
      } else if (point == Point.P5_COMMITTED) {
        inside.decrementAndGet();
      }
    }
  }

  private ErasureService serviceWith(ErasureProbe probe) {
    return new ErasureService(
        privacy.app.get(ErasureStore.class),
        privacy.app.get(ErasureLedger.class),
        privacy.app.get(ErasureGate.class),
        privacy.app.get(ErasureQueue.class),
        probe,
        privacy.app.get(Clock.class));
  }

  @Test
  @DisplayName("違う得意先 10 件を同時に。同時に進むのは 2 件まで。待ちきれないものは lock-timeout（gate）で断られ、再試行で成功する")
  void tenCustomersAtOnce() {
    var customers = new ArrayList<String>();
    for (var i = 0; i < 10; i++) {
      var customer = privacy.customer();
      customers.add(customer);
      privacy.order("O%06d".formatted(i + 1), customer, "shipped", PrivacyCase.TODAY.minusDays(3));
    }
    var occupancy = new Occupancy(1_200);
    var limited = serviceWith(occupancy);

    var results =
        Together.run(
            10,
            i -> limited.erase(PrivacyCase.STAFF, customers.get(i), null),
            Duration.ofSeconds(60));

    assertThat(occupancy.maximum.get()).isLessThanOrEqualTo(ErasureGate.SEATS);
    var refused = new ArrayList<Integer>();
    for (var i = 0; i < results.size(); i++) {
      var result = results.get(i);
      if (result instanceof Result.Refused<?> r) {
        assertThat(r.refusal().reason()).isEqualTo("lock-timeout");
        assertThat(r.refusal().details()).isEqualTo("gate");
        refused.add(i);
      } else {
        assertThat(kindOf(result)).isEqualTo(ErasureOutcome.Kind.COMPLETED);
      }
    }
    assertThat(refused).as("5 秒の予算で待ちきれなかった求め").isNotEmpty();
    for (var i : refused) {
      assertThat(kindOf(service.erase(PrivacyCase.STAFF, customers.get(i), null)))
          .isEqualTo(ErasureOutcome.Kind.COMPLETED);
    }
    assertThat(privacy.count("SELECT count(*) FROM customer WHERE anonymized_at IS NOT NULL"))
        .isEqualTo(10);
  }

  @Test
  @DisplayName("確定の途中の得意先に消す。確定が先に終われば、出荷前の受注が見つかって行わない（取りこぼしがない）")
  void confirmationInProgressIsNotMissed() throws Exception {
    var customer = privacy.customer();
    var locked = new CountDownLatch(1);
    var outcome = new AtomicInteger();
    try (var connection = privacy.database.ownerDataSource().getConnection()) {
      connection.setAutoCommit(false);
      try (var statement = connection.createStatement()) {
        // 確定の途中: 得意先の行を押さえたまま、受注を足す。
        statement.execute(
            "SELECT 1 FROM customer WHERE customer_id = '" + customer + "' FOR UPDATE");
        locked.countDown();
        var erasing =
            new Thread(() -> {
              var result = service.erase(PrivacyCase.STAFF, customer, null);
              outcome.set(kindOf(result) == ErasureOutcome.Kind.DECLINED ? 1 : 2);
            });
        erasing.start();
        Thread.sleep(1_500);
        statement.execute(
            "INSERT INTO shop_order (order_number, customer_id, submission_key, product_code,"
                + " product_name, price, delivery_date, ship_date, recipient_name, recipient_address,"
                + " recipient_phone, sender_name, message, status, ordered_at)"
                + " VALUES ('O000009', '"
                + customer
                + "', 'k9', 'PR1', '花束', 3300, DATE '2026-12-30', DATE '2026-12-29', '届け先', '東京都 1-1',"
                + " '0312345678', '贈り主', 'おめでとう', 'accepted', now())");
        connection.commit();
        erasing.join(TimeUnit.SECONDS.toMillis(30));
      }
    }

    assertThat(locked.getCount()).isZero();
    assertThat(outcome.get()).as("DECLINED").isEqualTo(1);
    assertThat(privacy.count("SELECT count(*) FROM shop_order WHERE recipient_name IS NOT NULL"))
        .isEqualTo(1);
    assertThat(privacy.count("SELECT count(*) FROM customer WHERE is_active AND name IS NOT NULL"))
        .isEqualTo(1);
  }

  @Test
  @DisplayName("消す取引と、同じ受注を注文番号の順に書き換える処理と、期限の消去の区切りが重なっても、行き詰まり 0。通常の lock-timeout は 0 件")
  void noDeadlockWithOtherWriters() throws Exception {
    var retention = privacy.app.get(Retention.class);
    var failures = new AtomicInteger();
    var timeouts = 0;
    for (var round = 0; round < 15; round++) {
      var customer = privacy.customer();
      var old = PrivacyCase.TODAY.minusYears(2);
      for (var n = 1; n <= 30; n++) {
        privacy.order("O%06d".formatted(round * 100 + n), customer, "shipped", old);
      }
      var stop = new AtomicBoolean(false);
      var first = round * 100 + 1;
      var writer =
          new Thread(() -> {
            try (var connection = privacy.database.ownerDataSource().getConnection()) {
              while (!stop.get()) {
                try (var statement =
                    connection.prepareStatement(
                        "UPDATE shop_order SET version = version + 1 WHERE order_number BETWEEN ? AND ?")) {
                  statement.setString(1, "O%06d".formatted(first));
                  statement.setString(2, "O%06d".formatted(first + 29));
                  statement.executeUpdate();
                } catch (java.sql.SQLException e) {
                  failures.incrementAndGet();
                }
              }
            } catch (java.sql.SQLException e) {
              failures.incrementAndGet();
            }
          });
      writer.start();
      var results =
          Together.run(
              2,
              i ->
                  i == 0
                      ? service.erase(PrivacyCase.STAFF, customer, null)
                      : retention.run(PrivacyCase.TODAY));
      stop.set(true);
      writer.join();

      assertThat(results.get(0)).isInstanceOf(Result.class);
      if (results.get(0) instanceof Result.Refused<?> refused) {
        timeouts++;
        assertThat(refused.refusal().reason()).isNotEqualTo("lock-timeout");
      }
      assertThat(results.get(1)).isNotInstanceOf(Throwable.class);
    }

    assertThat(failures.get()).as("行き詰まりなどの失敗").isZero();
    assertThat(timeouts).isZero();
    assertThat(privacy.count("SELECT count(*) FROM shop_order WHERE recipient_name IS NOT NULL"))
        .isZero();
  }

  @Test
  @DisplayName("求めの門の 2 席を埋めても、在庫を変える共通の門は動き、門は自分だけの席を持つ")
  void gateIsSeparateFromOtherGates() throws Exception {
    var gate = privacy.app.get(ErasureGate.class);
    var transactions = privacy.app.get(Transactions.class);
    var started = new CountDownLatch(ErasureGate.SEATS);
    var release = new CountDownLatch(1);
    var holders = new ArrayList<Thread>();
    for (var i = 0; i < ErasureGate.SEATS; i++) {
      var holder =
          new Thread(() ->
              gate.run(
                  new WaitBudget(WaitBudget.DEFAULT),
                  () -> {
                    started.countDown();
                    try {
                      release.await(20, TimeUnit.SECONDS);
                    } catch (InterruptedException e) {
                      Thread.currentThread().interrupt();
                    }
                    return null;
                  }));
      holders.add(holder);
      holder.start();
    }
    assertThat(started.await(10, TimeUnit.SECONDS)).isTrue();
    try {
      assertThat(gate.inUse()).isEqualTo(ErasureGate.SEATS);
      var result =
          transactions.runChangingStock(Actor.system("gate-check"), () -> Result.done("ok"));
      assertThat(result).isEqualTo(Result.done("ok"));
      assertThat(
              java.util.Arrays.stream(ErasureGate.class.getDeclaredFields())
                  .filter(field -> !java.lang.reflect.Modifier.isStatic(field.getModifiers()))
                  .map(field -> field.getType().getSimpleName())
                  .toList())
          .as("門は自分の ConcurrencyLimit だけを持つ")
          .containsExactly("ConcurrencyLimit");
    } finally {
      release.countDown();
      for (var holder : holders) {
        holder.join(10_000);
      }
    }
    assertThat(gate.inUse()).isZero();
  }
}
