package bouquet.purchasing;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.catalog.Catalog;
import bouquet.shared.Result;
import bouquet.shared.database.Transactions;
import bouquet.testing.Together;
import java.time.Duration;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u4")
@DisplayName("同時の門とロック待ちと押さえる順（BR27.2、NFR7.9、NFR7.12、NFR7.14）")
class PurchaseConcurrencyTest extends PurchaseCase {
  private static final LocalDate ARRIVAL = TODAY.plusDays(3);

  private static void holdInTransaction(int seconds, boolean locksItem) {
    app.get(Transactions.class)
        .runChangingStock(
            SATO,
            () -> {
              if (locksItem) {
                app.get(Catalog.class).lockItems(List.of("BA001"));
              }
              try {
                Thread.sleep(Duration.ofSeconds(seconds));
              } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
              }
              return Result.done(seconds);
            });
  }

  @Test
  @DisplayName("門を使い切らせると、9 件目は 5 秒で lock-timeout（原因 gate）になり、何も変わらない。門を通らない読み取りは影響を受けない")
  void gateExhaustion() {
    var holders = new Thread[8];
    for (var i = 0; i < holders.length; i++) {
      holders[i] = Thread.ofPlatform().start(() -> holdInTransaction(7, false));
    }
    sleep(500);

    var started = System.nanoTime();
    var result = purchasing.record(SATO, purchase("BA001", 100, ARRIVAL, 1));
    var waited = Duration.ofNanos(System.nanoTime() - started);
    var read = purchasing.find("P000001");

    assertThat(reasonOf(result)).isEqualTo("lock-timeout");
    assertThat(result.refusal().details()).isEqualTo("gate");
    assertThat(waited).isBetween(Duration.ofMillis(4_500), Duration.ofMillis(6_500));
    assertThat(read).isEmpty();
    assertThat(count("purchase_order")).isZero();
    assertThat(counter()).isZero();
    join(holders);
    assertThat(purchasing.record(SATO, purchase("BA001", 100, ARRIVAL, 1)).isDone()).isTrue();
  }

  @Test
  @DisplayName("単品を 6 秒押さえる操作があると、5 秒で lock-timeout（原因 lock）になり、何も変わらない")
  void lockWait() {
    var holder = Thread.ofPlatform().start(() -> holdInTransaction(7, true));
    sleep(500);

    var result = purchasing.record(SATO, purchase("BA001", 100, ARRIVAL, 1));

    assertThat(reasonOf(result)).isEqualTo("lock-timeout");
    assertThat(result.refusal().details()).isEqualTo("lock");
    assertThat(count("purchase_order")).isZero();
    assertThat(counter()).isZero();
    join(holder);
  }

  @Test
  @DisplayName("同じ単品に 10 人が 20 回ずつ記録しても、lock-timeout は 0 件で、番号は重ならない")
  void tenPeopleTwentyTimes() {
    var results =
        Together.run(
            10,
            person -> {
              var refused = 0;
              for (var i = 0; i < 20; i++) {
                var result =
                    purchasing.record(SATO, purchase("BA001", 100, ARRIVAL, person * 100 + i + 1));
                if (!result.isDone()) {
                  refused++;
                }
              }
              return refused;
            },
            Duration.ofMinutes(2));

    assertThat(results).containsOnly(0);
    assertThat(count("purchase_order")).isEqualTo(200);
    assertThat(counter()).isEqualTo(200);
    assertThat(new HashSet<>(orderStates())).hasSize(200);
  }

  @Test
  @DisplayName("同じ単品に 4 種類の操作を 10 本の流れで送っても、行き詰まりも途中までの変更も 0")
  void fourKindsOnSameItem() {
    var results =
        Together.run(
            10,
            person -> {
              var failures = 0;
              for (var i = 0; i < 5; i++) {
                var base = (person * 10 + i) * 10;
                var first = purchasing.record(SATO, purchase("BA001", 100, ARRIVAL, base + 1));
                var second = purchasing.record(SATO, purchase("BA001", 100, ARRIVAL, base + 2));
                var changed =
                    purchasing.changeArrival(
                        SATO,
                        new ArrivalChange(first.value().purchaseNumber(), 1, TODAY.plusDays(6)));
                var received =
                    purchasing.receive(
                        TANAKA,
                        new NewReceipt(
                            first.value().purchaseNumber(), 2, TODAY, 100, key(base + 3)));
                var cancelled = purchasing.cancel(SATO, second.value().purchaseNumber(), 1);
                for (Result<?> one : List.of(first, second, changed, received, cancelled)) {
                  if (!one.isDone()) {
                    failures++;
                  }
                }
              }
              return failures;
            },
            Duration.ofMinutes(2));

    assertThat(results).containsOnly(0);
    assertThat(count("purchase_order")).isEqualTo(100);
    assertThat(count("stock_lot")).isEqualTo(50);
    assertThat(count("stock_change")).isEqualTo(50);
    assertThat(count("planned_arrival")).isZero();
    assertThat(
            database
                .asOwner()
                .sql(
                    "SELECT count(*) FROM purchase_order WHERE status = 'received' AND lot_id IS NOT NULL")
                .query(Integer.class)
                .single())
        .isEqualTo(50);
    assertThat(counter()).isEqualTo(100);
  }

  private static void sleep(long millis) {
    try {
      Thread.sleep(millis);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }

  private static void join(Thread... threads) {
    for (var thread : threads) {
      try {
        thread.join();
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
    }
  }
}
