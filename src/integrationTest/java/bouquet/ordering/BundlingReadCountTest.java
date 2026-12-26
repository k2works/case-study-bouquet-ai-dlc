package bouquet.ordering;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.shared.Actor;
import bouquet.testing.Fixtures;
import bouquet.testing.TestDatabase;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u7")
@DisplayName("結束の取引の前の読み取りの数（接続の予算。NFR7.36）")
class BundlingReadCountTest {
  private static final List<String> QUERIES = Collections.synchronizedList(new ArrayList<>());
  private static final Actor STAFF = Actor.staff("sato", false);

  private static OrderCase orders;

  @BeforeAll
  static void start() {
    orders = new OrderCase(TestDatabase.migrated(), QUERIES);
  }

  @AfterAll
  static void stop() {
    orders.close();
  }

  @Test
  @DisplayName("結束する受注の数だけ、取引の前に 1 件ずつ読み直さない（読み取りは、日の全体の 1 回にまとめる）")
  void doesNotReadEachTargetBeforeTheTransaction() {
    orders.clear();
    orders.item("BA001", 50);
    orders.item("BA002", 50);
    orders.product("PR1", "BA001", "BA002");
    Fixtures.staff(orders.owner(), "sato", "佐藤", false);
    var ordering = orders.app.get(Ordering.class);
    var delivery =
        LocalDate.ofInstant(orders.clock.instant(), java.time.ZoneId.of("Asia/Tokyo")).plusDays(2);
    var targets = new ArrayList<BundlingTarget>();
    for (var i = 0; i < 10; i++) {
      var order =
          ordering
              .confirmOrder(
                  orders.customer(),
                  OrderCase.request(UUID.randomUUID().toString(), "PR1", delivery))
              .value()
              .order();
      targets.add(new BundlingTarget(order.orderNumber(), order.version()));
    }
    orders.clock.set("2026-04-02T00:15:00Z");
    QUERIES.clear();

    var result = ordering.bundleOrders(STAFF, targets);

    assertThat(result.isDone()).isTrue();
    var reads = QUERIES.stream().filter("ordering.findOrder"::equals).count();
    // 結果の返しに、結束した受注を 1 件ずつ読み直す分（10 件）だけが残る。取引の前の読み取りで 10 件を足さない。
    assertThat(reads).isLessThanOrEqualTo(targets.size());
  }
}
