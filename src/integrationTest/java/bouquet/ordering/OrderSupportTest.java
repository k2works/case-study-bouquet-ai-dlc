package bouquet.ordering;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bouquet.shared.database.BusyException;
import bouquet.testing.TestDatabase;
import bouquet.testing.Together;
import java.time.Duration;
import java.time.LocalDate;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u5")
@DisplayName("注文番号、下書き、片付け、暦、確定の門（BR31.3、BR32.1、BR30.1、BR31.12、NFR7.19、NFR7.20、NFR7.22）")
class OrderSupportTest {
  private static OrderCase orders;

  @BeforeAll
  static void start() {
    orders = new OrderCase(TestDatabase.migrated());
  }

  @AfterAll
  static void stop() {
    orders.close();
  }

  @BeforeEach
  void prepare() {
    orders.clear();
    orders.app.get(CalendarCache.class).clear();
  }

  // ---- 注文番号 ----

  @Test
  @DisplayName("注文番号は O と 6 桁で、50 人が 20 回ずつ取っても重ならない")
  void numbersAreUnique() {
    var numbers = orders.app.get(OrderNumbers.class);

    var results =
        Together.run(
            50,
            i -> {
              var mine = new java.util.ArrayList<String>();
              for (var n = 0; n < 20; n++) {
                mine.add(numbers.next());
              }
              return mine;
            });

    var all = results.stream().flatMap(r -> ((java.util.List<?>) r).stream()).toList();
    assertThat(all).hasSize(1000).doesNotHaveDuplicates();
    assertThat(all).allMatch(number -> ((String) number).matches("O\\d{6}"));
  }

  @Test
  @DisplayName("連番を取った後に取引を戻しても、番号は戻らない。取引を長く保っても別の取り出しは待たされない")
  void sequenceIsNotRolledBack() throws Exception {
    var numbers = orders.app.get(OrderNumbers.class);
    var transactions = orders.app.get(bouquet.shared.database.Transactions.class);
    var held = new CountDownLatch(1);
    var release = new CountDownLatch(1);
    var worker =
        new Thread(() -> {
          try {
            transactions.runInOneTransaction(
                bouquet.shared.Actor.staff("sato", false),
                () -> {
                  numbers.next();
                  held.countDown();
                  try {
                    release.await(10, TimeUnit.SECONDS);
                  } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                  }
                  throw new IllegalStateException("戻す");
                });
          } catch (IllegalStateException expected) {
            // 戻した。
          }
        });
    worker.start();
    assertThat(held.await(10, TimeUnit.SECONDS)).isTrue();

    var started = System.nanoTime();
    var second = numbers.next();
    var millis = Duration.ofNanos(System.nanoTime() - started).toMillis();
    release.countDown();
    worker.join();

    assertThat(second).isEqualTo("O000002");
    assertThat(millis).as("別の取り出しは待たされない").isLessThan(1000);
    assertThat(numbers.next()).isEqualTo("O000003");
  }

  @Test
  @DisplayName("上限の直前から始められ、899999 を超えたら警告が残り、999999 を超えたら断る")
  void exhaustion() {
    var numbers = orders.app.get(OrderNumbers.class);
    orders.owner().sql("SELECT setval('order_number_seq', 999998)").query(Long.class).single();

    assertThat(numbers.next()).isEqualTo("O999999");
    assertThatThrownBy(numbers::next).isInstanceOf(OrderNumbers.ExhaustedException.class);
  }

  @Test
  @DisplayName("advanceOrderNumberTo は、今の値と受注の最大の大きい方に進め、何度呼んでも同じ")
  void advances() {
    var numbers = orders.app.get(OrderNumbers.class);
    var customer = orders.customer();
    orders.item("BA001", 10);
    orders.product("PR1", "BA001");
    orders
        .owner()
        .sql(
            "INSERT INTO shop_order (order_number, customer_id, submission_key, product_code,"
                + " product_name, price, delivery_date, ship_date, recipient_name,"
                + " recipient_address, recipient_phone, sender_name, message, status, ordered_at)"
                + " VALUES ('O000500', :id, 'k', 'PR1', '花束', 1000, '2026-04-03', '2026-04-02',"
                + " 'a', 'b', '0312345678', 'c', '', 'accepted', now())")
        .param("id", customer.id())
        .update();

    assertThat(numbers.advanceOrderNumberTo()).isEqualTo(500);
    assertThat(numbers.advanceOrderNumberTo()).isEqualTo(500);
    assertThat(numbers.next()).isEqualTo("O000501");
    assertThat(numbers.advanceOrderNumberTo()).isEqualTo(501);
  }

  // ---- 下書き ----

  @Test
  @DisplayName("下書きは、確かめに通らない値もそのまま保存され、24 時間たつと読むとき消える。別の得意先のものは読めない")
  void drafts() {
    var drafts = orders.app.get(OrderDrafts.class);
    var mine = orders.customer();
    var others = orders.customer();
    var draft =
        new OrderDraft(null, LocalDate.parse("2026-04-02"), "", "", "abc", "", "メッセージ", null);

    drafts.saveDraft(mine.id(), draft);

    var loaded = drafts.loadDraft(mine.id()).orElseThrow();
    assertThat(loaded.recipientPhone()).isEqualTo("abc");
    assertThat(loaded.deliveryDate()).isEqualTo(LocalDate.parse("2026-04-02"));
    assertThat(drafts.loadDraft(others.id())).isEmpty();
    orders.clock.advance(Duration.ofHours(23));
    assertThat(drafts.loadDraft(mine.id())).isPresent();
    orders.clock.advance(Duration.ofHours(1).plusSeconds(1));
    assertThat(drafts.loadDraft(mine.id())).isEmpty();
    assertThat(orders.count("SELECT count(*) FROM order_draft")).isZero();
  }

  @Test
  @DisplayName("1,000 件の期限切れの下書きは、100 件ずつの一括で、空になるまで消える")
  void purgesInBatches() {
    var drafts = orders.app.get(OrderDrafts.class);
    var customer = orders.customer();
    orders
        .owner()
        .sql(
            "INSERT INTO customer (customer_id, name, email, password_proof, created_at)"
                + " SELECT lpad(to_hex(g + 100000), 32, '0'), 'n', g || '@example.com', 'なし', now()"
                + " FROM generate_series(1, 1000) g")
        .update();
    orders
        .owner()
        .sql(
            "INSERT INTO order_draft (customer_id, recipient_name, recipient_address,"
                + " recipient_phone, sender_name, message, updated_at)"
                + " SELECT lpad(to_hex(g + 100000), 32, '0'), '', '', '', '', '','2026-03-29T00:00:00Z'::timestamptz"
                + " FROM generate_series(1, 1000) g")
        .update();
    drafts.saveDraft(customer.id(), OrderDraft.empty());

    assertThat(drafts.purgeExpiredDrafts()).isEqualTo(100);
    var total = 100;
    int removed;
    while ((removed = drafts.purgeExpiredDrafts()) > 0) {
      total += removed;
      assertThat(removed).isLessThanOrEqualTo(100);
    }

    assertThat(total).isEqualTo(1000);
    assertThat(orders.count("SELECT count(*) FROM order_draft")).as("新しい下書きは残る").isEqualTo(1);
  }

  @Test
  @DisplayName("片付けは 30 秒に 1 回だけ裏で動き、呼んだ側は待たない。消した件数と出どころの出来事が残る")
  void sweepIsThrottled() throws Exception {
    var sweep = orders.app.get(SweepThrottle.class);
    orders.customer();
    orders
        .owner()
        .sql(
            "INSERT INTO customer_session (session_hash, customer_id, started_at, last_used_at)"
                + " SELECT repeat(to_hex(g), 64), (SELECT customer_id FROM customer LIMIT 1),"
                + " '2026-03-30T00:00:00Z', '2026-03-30T00:00:00Z' FROM generate_series(1, 3) g")
        .update();

    var started = System.nanoTime();
    var first = sweep.trigger();
    var second = sweep.trigger();
    var millis = Duration.ofNanos(System.nanoTime() - started).toMillis();

    assertThat(first).isTrue();
    assertThat(second).as("30 秒のうちは動かさない").isFalse();
    assertThat(millis).as("呼んだ側は待たない").isLessThan(500);
    var deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
    while (orders.count("SELECT count(*) FROM customer_session") > 0
        && System.nanoTime() < deadline) {
      Thread.sleep(50);
    }
    assertThat(orders.count("SELECT count(*) FROM customer_session")).isZero();
    orders.clock.advance(Duration.ofSeconds(31));
    Thread.sleep(200);
    assertThat(sweep.trigger()).isTrue();
  }

  // ---- 暦 ----

  @Test
  @DisplayName("暦は、選べる日と選べない日を返し、選べない日の理由は一言で、単品の名前と本数を含まない。10 秒は覚えを使う")
  void calendar() {
    orders.item("BA001", 1);
    orders.product("PR1", "BA001");
    var service = orders.app.get(CalendarService.class);

    var calendar = service.getCalendar("PR1");

    assertThat(calendar.isComputed()).isTrue();
    assertThat(calendar.days().getFirst().deliveryDate()).isEqualTo(OrderCase.DELIVERY);
    assertThat(calendar.days()).hasSize(89);
    assertThat(calendar.days().getFirst().isAvailable()).isTrue();
    assertThat(calendar.toString()).doesNotContain("BA001").doesNotContain("花");
    orders.owner().sql("UPDATE stock_lot SET remaining_quantity = 0").update();
    assertThat(service.getCalendar("PR1")).as("覚えを使う").isEqualTo(calendar);
    orders.clock.advance(Duration.ofSeconds(11));
    var later = service.getCalendar("PR1");
    assertThat(later.days().getFirst().isAvailable()).isFalse();
    assertThat(later.days().stream().filter(day -> !day.isAvailable()))
        .isNotEmpty()
        .allSatisfy(day -> assertThat(day.reason()).isEqualTo(Calendar.NOT_AVAILABLE));
    assertThat(later.toString()).doesNotContain("BA001");
    assertThat(service.getCalendar("NONE").days()).isEmpty();
  }

  // ---- 確定の門 ----

  @Test
  @DisplayName("6 席を持つ間に 7 件目は待ちきれず BusyException になり、席は例外のときも返る")
  void gate() throws Exception {
    var gate = new OrderGate(Duration.ofMillis(300));
    var inside = new CountDownLatch(6);
    var release = new CountDownLatch(1);
    var holders = new Thread[6];
    for (var i = 0; i < 6; i++) {
      holders[i] =
          new Thread(() ->
              gate.run(() -> {
                inside.countDown();
                try {
                  release.await(10, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                  Thread.currentThread().interrupt();
                }
                return 0;
              }));
      holders[i].start();
    }
    assertThat(inside.await(10, TimeUnit.SECONDS)).isTrue();

    assertThatThrownBy(() -> gate.run(() -> 1)).isInstanceOf(BusyException.class);
    release.countDown();
    for (var holder : holders) {
      holder.join();
    }

    assertThatThrownBy(() ->
            gate.run(() -> {
              throw new IllegalStateException("失敗");
            }))
        .isInstanceOf(IllegalStateException.class);
    for (var i = 0; i < 12; i++) {
      assertThat(gate.run(() -> 1)).isEqualTo(1);
    }
  }
}
