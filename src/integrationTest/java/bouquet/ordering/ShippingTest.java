package bouquet.ordering;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bouquet.ordering.calculation.OrderStates;
import bouquet.shared.Actor;
import bouquet.shared.Refusal;
import bouquet.testing.Fixtures;
import bouquet.testing.TestDatabase;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u7")
@DisplayName("出荷と出荷できず（BR41.1、BR42.1、BR42.2、AC7.3.1 から AC7.4.3）")
class ShippingTest {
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
    orders.owner().sql("DROP TRIGGER IF EXISTS inject ON operation_entry").update();
    orders.item("BA001", 10);
    orders.item("BA002", 10);
    orders.product("PR1", "BA001", "BA002");
    Fixtures.staff(orders.owner(), "sato", "佐藤", false);
  }

  private Order accepted() {
    var delivery =
        LocalDate.ofInstant(orders.clock.instant(), java.time.ZoneId.of("Asia/Tokyo")).plusDays(2);
    var request = OrderCase.request(UUID.randomUUID().toString(), "PR1", delivery);
    return ordering.confirmOrder(orders.customer(), request).value().order();
  }

  private Order bundled() {
    var made = accepted();
    orders.clock.set(SHIP_DAY);
    return ordering.bundleOrders(STAFF, List.of(target(made))).value().getFirst();
  }

  private static BundlingTarget target(Order order) {
    return new BundlingTarget(order.orderNumber(), order.version());
  }

  private String fingerprint() {
    return orders
        .owner()
        .sql(
            """
            SELECT (SELECT coalesce(string_agg(lot_id || ':' || remaining_quantity, ',' ORDER BY lot_id), '') FROM stock_lot)
              || '|' || (SELECT count(*) FROM stock_change)
              || '|' || (SELECT count(*) FROM planned_use)
              || '|' || (SELECT coalesce(string_agg(order_number || status || version, ',' ORDER BY order_number), '') FROM shop_order)
              || '|' || (SELECT count(*) FROM operation_entry)
            """)
        .query(String.class)
        .single();
  }

  // ---- 出荷 ----

  @Test
  @DisplayName("結束済みの受注を出荷済みにし、出荷済みにした日を残す。在庫と使用予定は変えない")
  void ships() {
    var one = bundled();
    var stockBefore =
        orders.count("SELECT sum(remaining_quantity) FROM stock_lot")
            + 1000 * orders.count("SELECT count(*) FROM stock_change");

    var result = ordering.shipOrders(STAFF, List.of(target(one)));

    assertThat(result.value().getFirst().status()).isEqualTo(OrderStates.SHIPPED);
    assertThat(result.value().getFirst().shippedOn()).isEqualTo(LocalDate.parse("2026-04-02"));
    assertThat(
            orders.count("SELECT sum(remaining_quantity) FROM stock_lot")
                + 1000 * orders.count("SELECT count(*) FROM stock_change"))
        .isEqualTo(stockBefore);
    assertThat(
            orders.count(
                "SELECT count(*) FROM operation_entry WHERE operation_kind = 'order.shipped'"))
        .isEqualTo(1);
  }

  @Test
  @DisplayName("受付済みを選ぶと断る。1 件でも断ると全部が元のまま")
  void refusesAcceptedAndKeepsAll() {
    var ready = bundled();
    var notBundled = accepted();
    var before = fingerprint();

    var result = ordering.shipOrders(STAFF, List.of(target(ready), target(notBundled)));

    assertThat(result.refusal().reason()).isEqualTo(Ordering.TRANSITION_NOT_ALLOWED);
    assertThat(result.refusal().details()).isEqualTo(OrderStates.ACCEPTED);
    assertThat(fingerprint()).isEqualTo(before);
  }

  @Test
  @DisplayName("同じ版の 2 回目は changed-by-other")
  void secondShipIsRefused() {
    var one = bundled();
    ordering.shipOrders(STAFF, List.of(target(one))).value();

    var again = ordering.shipOrders(STAFF, List.of(target(one)));

    assertThat(again.refusal().reason()).isEqualTo(Refusal.CHANGED_BY_OTHER);
  }

  @Test
  @DisplayName("操作の記録の失敗を差し込むと、出荷は全部が前のまま")
  void shipRollsBack() {
    var firstMade = accepted();
    var secondMade = accepted();
    orders.clock.set(SHIP_DAY);
    var both = ordering.bundleOrders(STAFF, List.of(target(firstMade), target(secondMade))).value();
    var first = both.get(0);
    var secondBundled = both.get(1);
    var before = fingerprint();
    orders
        .owner()
        .sql(
            """
            CREATE OR REPLACE FUNCTION inject_failure() RETURNS trigger AS $$
            BEGIN
              IF (SELECT count(*) FROM operation_entry WHERE operation_kind = 'order.shipped') >= 1 THEN
                RAISE EXCEPTION 'injected-ship';
              END IF;
              RETURN NEW;
            END $$ LANGUAGE plpgsql
            """)
        .update();
    orders
        .owner()
        .sql(
            "CREATE TRIGGER inject BEFORE INSERT ON operation_entry FOR EACH ROW"
                + " WHEN (NEW.operation_kind = 'order.shipped') EXECUTE FUNCTION inject_failure()")
        .update();

    try {
      assertThatThrownBy(
              () -> ordering.shipOrders(STAFF, List.of(target(first), target(secondBundled))))
          .hasMessageContaining("injected-ship");
      assertThat(fingerprint()).isEqualTo(before);
    } finally {
      orders.owner().sql("DROP TRIGGER inject ON operation_entry").update();
    }
  }

  @Test
  @DisplayName("得意先の ID では出荷できない。選ばない、上限を超える、重なりは invalid-input")
  void shipChecksInput() {
    var one = bundled();

    assertThat(ordering.shipOrders(orders.customer(), List.of(target(one))).refusal().reason())
        .isEqualTo(Refusal.NOT_LOGGED_IN);
    assertThat(ordering.shipOrders(STAFF, List.of()).refusal().reason())
        .isEqualTo(Refusal.INVALID_INPUT);
    assertThat(ordering.shipOrders(STAFF, List.of(target(one), target(one))).refusal().reason())
        .isEqualTo(Refusal.INVALID_INPUT);
    assertThat(
            ordering
                .shipOrders(STAFF, List.of(new BundlingTarget("O999999", 1)))
                .refusal()
                .reason())
        .isEqualTo(Refusal.NOT_FOUND);
  }

  @Test
  @DisplayName("出荷の 1 回の上限は 100 件（結束の 50 件より多い）。51 件と 100 件は件数では断らず、101 件は invalid-input")
  void shipCapIsOneHundred() {
    assertThat(shipTargets(51)).isNotEqualTo(Refusal.INVALID_INPUT);
    assertThat(shipTargets(100)).isNotEqualTo(Refusal.INVALID_INPUT);
    assertThat(shipTargets(101)).isEqualTo(Refusal.INVALID_INPUT);
    // 結束の上限は 50 件のまま。
    var fiftyOne =
        java.util.stream.IntStream.rangeClosed(1, 51)
            .mapToObj(n -> new BundlingTarget("O%06d".formatted(900_000 + n), 1))
            .toList();
    assertThat(ordering.bundleOrders(STAFF, fiftyOne).refusal().reason())
        .isEqualTo(Refusal.INVALID_INPUT);
  }

  /** 存在しない受注番号 count 件を出荷に出したときの断りの理由（件数の確かめを通れば、ない受注として断られる）。 */
  private static String shipTargets(int count) {
    var targets =
        java.util.stream.IntStream.rangeClosed(1, count)
            .mapToObj(n -> new BundlingTarget("O%06d".formatted(900_000 + n), 1))
            .toList();
    return ordering.shipOrders(STAFF, targets).refusal().reason();
  }

  // ---- 出荷できず ----

  @Test
  @DisplayName("出荷日が過ぎた受付済みを出荷できずにし、使用予定を外す。在庫の本数は変えない")
  void marksCouldNotShip() {
    var one = accepted();
    orders.clock.set("2026-04-04T00:15:00Z");
    var stock = orders.count("SELECT sum(remaining_quantity) FROM stock_lot");

    var result = ordering.markCouldNotShip(STAFF, one.orderNumber(), one.version());

    assertThat(result.value().status()).isEqualTo(OrderStates.COULD_NOT_SHIP);
    assertThat(result.value().couldNotShipOn()).isEqualTo(LocalDate.parse("2026-04-04"));
    assertThat(orders.count("SELECT count(*) FROM planned_use")).isZero();
    assertThat(orders.count("SELECT sum(remaining_quantity) FROM stock_lot")).isEqualTo(stock);
    assertThat(
            orders.count(
                "SELECT count(*) FROM operation_entry WHERE operation_kind = 'order.could-not-ship'"))
        .isEqualTo(1);
  }

  @Test
  @DisplayName("出荷日の当日でも、材料が足りなくても、出荷できずにできる")
  void couldNotShipOnTheDay() {
    var one = accepted();
    orders.clock.set(SHIP_DAY);
    orders.owner().sql("UPDATE stock_lot SET remaining_quantity = 0").update();

    assertThat(ordering.markCouldNotShip(STAFF, one.orderNumber(), one.version()).isDone())
        .isTrue();
  }

  @Test
  @DisplayName("出荷日が明日以降は not-yet、結束済みは transition-not-allowed。何も変わらない")
  void refusesNotYetAndBundled() {
    var future = accepted();
    var before = fingerprint();
    assertThat(
            ordering
                .markCouldNotShip(STAFF, future.orderNumber(), future.version())
                .refusal()
                .reason())
        .isEqualTo("not-yet");
    assertThat(fingerprint()).isEqualTo(before);

    var done = bundled();
    assertThat(
            ordering.markCouldNotShip(STAFF, done.orderNumber(), done.version()).refusal().reason())
        .isEqualTo(Ordering.TRANSITION_NOT_ALLOWED);
  }

  @Test
  @DisplayName("同じ版の 2 回目は changed-by-other。ない受注は not-found。得意先は断る")
  void couldNotShipChecks() {
    var one = accepted();
    orders.clock.set(SHIP_DAY);
    ordering.markCouldNotShip(STAFF, one.orderNumber(), one.version()).value();

    assertThat(
            ordering.markCouldNotShip(STAFF, one.orderNumber(), one.version()).refusal().reason())
        .isEqualTo(Refusal.CHANGED_BY_OTHER);
    assertThat(ordering.markCouldNotShip(STAFF, "O999999", 1).refusal().reason())
        .isEqualTo(Refusal.NOT_FOUND);
    assertThat(
            ordering.markCouldNotShip(orders.customer(), one.orderNumber(), 1).refusal().reason())
        .isEqualTo(Refusal.NOT_LOGGED_IN);
  }

  @Test
  @DisplayName("使用予定の削除の失敗を差し込むと、出荷できずは全部が前のまま")
  void couldNotShipRollsBack() {
    var one = accepted();
    orders.clock.set(SHIP_DAY);
    var before = fingerprint();
    orders
        .owner()
        .sql(
            """
            CREATE OR REPLACE FUNCTION inject_failure() RETURNS trigger AS $$
            BEGIN RAISE EXCEPTION 'injected-cns'; END $$ LANGUAGE plpgsql
            """)
        .update();
    orders
        .owner()
        .sql(
            "CREATE TRIGGER inject BEFORE INSERT ON operation_entry FOR EACH ROW"
                + " EXECUTE FUNCTION inject_failure()")
        .update();

    try {
      assertThatThrownBy(() -> ordering.markCouldNotShip(STAFF, one.orderNumber(), one.version()))
          .hasMessageContaining("injected-cns");
      assertThat(fingerprint()).isEqualTo(before);
    } finally {
      orders.owner().sql("DROP TRIGGER inject ON operation_entry").update();
    }
  }

  private void injectOnOrderUpdate(String newStatus, String message) {
    orders
        .owner()
        .sql(
            "CREATE OR REPLACE FUNCTION inject_order_failure() RETURNS trigger AS $$"
                + " BEGIN IF (SELECT count(*) FROM shop_order WHERE status = '"
                + newStatus
                + "') >= "
                + (newStatus.equals("shipped") ? 1 : 0)
                + " THEN RAISE EXCEPTION '"
                + message
                + "'; END IF; RETURN NEW; END $$ LANGUAGE plpgsql")
        .update();
    orders
        .owner()
        .sql(
            "CREATE TRIGGER inject_order BEFORE UPDATE ON shop_order FOR EACH ROW"
                + " WHEN (NEW.status = '"
                + newStatus
                + "') EXECUTE FUNCTION inject_order_failure()")
        .update();
  }

  @Test
  @DisplayName("受注の状態の更新の途中（2 件目）の失敗でも、出荷は全部が前のまま")
  void shipRollsBackAtTheSecondOrder() {
    var firstMade = accepted();
    var secondMade = accepted();
    orders.clock.set(SHIP_DAY);
    var both = ordering.bundleOrders(STAFF, List.of(target(firstMade), target(secondMade))).value();
    var before = fingerprint();
    injectOnOrderUpdate("shipped", "injected-order-ship");

    try {
      assertThatThrownBy(
              () -> ordering.shipOrders(STAFF, List.of(target(both.get(0)), target(both.get(1)))))
          .hasMessageContaining("injected-order-ship");
      assertThat(fingerprint()).isEqualTo(before);
    } finally {
      orders.owner().sql("DROP TRIGGER inject_order ON shop_order").update();
    }
    assertThat(
            ordering.shipOrders(STAFF, List.of(target(both.get(0)), target(both.get(1)))).isDone())
        .as("外すと、同じ入力で成功する")
        .isTrue();
  }

  @Test
  @DisplayName("受注の状態の更新の失敗でも、出荷できずは全部が前のまま。外すと同じ入力で成功する")
  void couldNotShipRollsBackAtTheOrderUpdate() {
    var one = accepted();
    orders.clock.set(SHIP_DAY);
    var before = fingerprint();
    injectOnOrderUpdate("could-not-ship", "injected-order-cns");

    try {
      assertThatThrownBy(() -> ordering.markCouldNotShip(STAFF, one.orderNumber(), one.version()))
          .hasMessageContaining("injected-order-cns");
      assertThat(fingerprint()).isEqualTo(before);
    } finally {
      orders.owner().sql("DROP TRIGGER inject_order ON shop_order").update();
    }
    assertThat(ordering.markCouldNotShip(STAFF, one.orderNumber(), one.version()).isDone())
        .isTrue();
  }

  @Test
  @DisplayName("使用予定を外す途中の失敗でも、出荷できずは全部が前のまま。外すと同じ入力で成功する")
  void couldNotShipRollsBackAtThePlannedUseRemoval() {
    var one = accepted();
    orders.clock.set(SHIP_DAY);
    var before = fingerprint();
    orders
        .owner()
        .sql(
            "CREATE OR REPLACE FUNCTION inject_use_failure() RETURNS trigger AS $$"
                + " BEGIN RAISE EXCEPTION 'injected-use'; END $$ LANGUAGE plpgsql")
        .update();
    orders
        .owner()
        .sql(
            "CREATE TRIGGER inject_use BEFORE DELETE ON planned_use FOR EACH ROW"
                + " EXECUTE FUNCTION inject_use_failure()")
        .update();

    try {
      assertThatThrownBy(() -> ordering.markCouldNotShip(STAFF, one.orderNumber(), one.version()))
          .hasMessageContaining("injected-use");
      assertThat(fingerprint()).isEqualTo(before);
    } finally {
      orders.owner().sql("DROP TRIGGER inject_use ON planned_use").update();
    }
    assertThat(ordering.markCouldNotShip(STAFF, one.orderNumber(), one.version()).isDone())
        .isTrue();
  }

  // ---- 読み取り ----

  @Test
  @DisplayName("結束指示: 対象の受注がなければ、空の指示を返す（AC7.1.3）。今日も今日以外も")
  void instructionWithoutOrders() {
    orders.clock.set(SHIP_DAY);

    var today = ordering.getBundlingInstruction(STAFF, LocalDate.parse("2026-04-02")).value();
    var other = ordering.getBundlingInstruction(STAFF, LocalDate.parse("2026-04-09")).value();

    for (var empty : List.of(today, other)) {
      assertThat(empty.products()).isEmpty();
      assertThat(empty.itemTotals()).isEmpty();
      assertThat(empty.sufficient()).isEmpty();
      assertThat(empty.insufficient()).isEmpty();
      assertThat(empty.lotUses()).isEmpty();
    }
  }

  @Test
  @DisplayName("結束指示（今日）: 100 件を超える日も、日の全体で 1 回割り当てて、全件を示す")
  void instructionForMoreThanAHundredOrders() {
    orders
        .owner()
        .sql("UPDATE stock_lot SET received_quantity = 1000, remaining_quantity = 1000")
        .update();
    for (var i = 0; i < 101; i++) {
      accepted();
    }
    orders.clock.set(SHIP_DAY);

    var instruction = ordering.getBundlingInstruction(STAFF, LocalDate.parse("2026-04-02")).value();

    assertThat(instruction.sufficient()).hasSize(101);
    assertThat(instruction.insufficient()).isEmpty();
    assertThat(instruction.itemTotals().stream().mapToInt(t -> t.quantity()).sum())
        .as("1 受注あたり 2 本")
        .isEqualTo(202);
  }

  @Test
  @DisplayName("結束指示（今日）: 商品ごとの作る数、単品ごとの合計、使う入荷分、足りない受注")
  void readsInstruction() {
    var made = new ArrayList<Order>();
    made.add(accepted());
    made.add(accepted());
    orders.clock.set(SHIP_DAY);
    orders
        .owner()
        .sql("UPDATE stock_lot SET remaining_quantity = 1 WHERE item_code = 'BA001'")
        .update();

    var instruction = ordering.getBundlingInstruction(STAFF, LocalDate.parse("2026-04-02")).value();

    assertThat(instruction.today()).isTrue();
    assertThat(instruction.products())
        .singleElement()
        .satisfies(product -> {
          assertThat(product.makeCount()).isEqualTo(2);
          assertThat(product.itemTotals()).hasSize(2);
        });
    assertThat(instruction.sufficient())
        .extracting(BundlingInstruction.Row::orderNumber)
        .containsExactly(made.getFirst().orderNumber());
    assertThat(instruction.insufficient())
        .singleElement()
        .satisfies(row ->
            assertThat(row.shortItems())
                .extracting(item -> item.itemCode())
                .containsExactly("BA001"));
    assertThat(instruction.lotUses()).isNotEmpty();
  }

  @Test
  @DisplayName("結束指示（今日以外）: 作る数と合計だけで、入荷分は示さない。過ぎた日は記録のない受注を示す")
  void readsInstructionOfOtherDays() {
    accepted();
    orders.clock.set("2026-04-03T00:15:00Z");

    var past = ordering.getBundlingInstruction(STAFF, LocalDate.parse("2026-04-02")).value();
    var future = ordering.getBundlingInstruction(STAFF, LocalDate.parse("2026-04-09")).value();

    assertThat(past.today()).isFalse();
    assertThat(past.lotUses()).isEmpty();
    assertThat(past.overdue()).hasSize(1);
    assertThat(past.products()).hasSize(1);
    assertThat(future.products()).isEmpty();
    assertThat(future.overdue()).isEmpty();
  }

  @Test
  @DisplayName("出荷の区切りと、出荷できずの月ごとの件数（0 件の月も含む）と、月の一覧")
  void readsBundledAndMonthly() {
    var done = bundled();
    var late = accepted();
    orders.clock.set("2026-04-05T00:15:00Z");
    ordering.markCouldNotShip(STAFF, late.orderNumber(), late.version()).value();

    var bundledList = ordering.listBundledOrders(STAFF, LocalDate.parse("2026-04-02")).value();
    var months = ordering.countCouldNotShipByMonth(STAFF, null, null).value();
    var april = ordering.listCouldNotShipOfMonth(STAFF, java.time.YearMonth.of(2026, 4)).value();

    assertThat(bundledList).extracting(Order::orderNumber).containsExactly(done.orderNumber());
    assertThat(months).hasSize(12);
    assertThat(months.getFirst().count()).isEqualTo(1);
    assertThat(months.getLast().count()).isZero();
    assertThat(april).extracting(Order::orderNumber).containsExactly(late.orderNumber());
    assertThat(
            ordering
                .countCouldNotShipByMonth(
                    STAFF, java.time.YearMonth.of(2026, 5), java.time.YearMonth.of(2026, 4))
                .refusal()
                .reason())
        .isEqualTo(Refusal.INVALID_INPUT);
  }

  @Test
  @DisplayName("S2 の材料: 出荷日を過ぎて記録のない受注（10 件まで）と総数、今日まだ終わっていない件数")
  void readsShipmentSummary() {
    orders
        .owner()
        .sql("UPDATE stock_lot SET remaining_quantity = 100, received_quantity = 100")
        .update();
    for (var i = 0; i < 12; i++) {
      accepted();
    }
    orders.clock.set("2026-04-03T00:15:00Z");

    var summary = ordering.readShipmentSummary();

    assertThat(summary.unrecordedTotal()).isEqualTo(12);
    assertThat(summary.unrecorded()).hasSize(10);
    assertThat(summary.openToday()).isZero();
  }

  // ---- 整合の確認 ----

  @Test
  @DisplayName("結束の整合: 普通に結束した後はずれ 0。行を消す、本数を変える、使用予定を足す、受注番号を変えると、それぞれ報告される")
  void reportsGaps() {
    var one = bundled();
    assertThat(ordering.bundlingGaps()).isEmpty();

    orders
        .owner()
        .sql(
            "INSERT INTO planned_use (planned_use_id, order_number, item_code, ship_date, quantity)"
                + " VALUES ('pu-x', :n, 'BA001', '2026-04-02', 1)")
        .param("n", one.orderNumber())
        .update();
    assertThat(ordering.bundlingGaps())
        .containsExactly(new BundlingGap(one.orderNumber(), BundlingGap.PLANNED_USE_LEFT));
    orders.owner().sql("DELETE FROM planned_use").update();

    orders
        .owner()
        .sql(
            "UPDATE stock_change SET quantity = -2, quantity_after = quantity_before - 2"
                + " WHERE order_number = :n AND lot_id = 'L-BA001'")
        .param("n", one.orderNumber())
        .update();
    assertThat(ordering.bundlingGaps())
        .containsExactly(new BundlingGap(one.orderNumber(), BundlingGap.QUANTITY_MISMATCH));
    orders
        .owner()
        .sql(
            "UPDATE stock_change SET quantity = -1, quantity_after = quantity_before - 1"
                + " WHERE order_number = :n AND lot_id = 'L-BA001'")
        .param("n", one.orderNumber())
        .update();

    var removed =
        orders
            .owner()
            .sql("DELETE FROM stock_change WHERE order_number = :n")
            .param("n", one.orderNumber())
            .update();
    assertThat(removed).isEqualTo(2);
    assertThat(ordering.bundlingGaps())
        .containsExactly(new BundlingGap(one.orderNumber(), BundlingGap.RECORD_MISSING));

    var other = accepted();
    orders
        .owner()
        .sql(
            "INSERT INTO stock_change (stock_change_id, lot_id, kind, quantity, quantity_before,"
                + " quantity_after, business_date, order_number, recorded_at)"
                + " VALUES ('sc-x', 'L-BA001', 'bundled', -1, 5, 4, '2026-04-02', :n, now())")
        .param("n", other.orderNumber())
        .update();
    assertThat(ordering.bundlingGaps())
        .contains(new BundlingGap(other.orderNumber(), BundlingGap.RECORD_ORPHAN));
  }
}
