package bouquet.ordering;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bouquet.ordering.calculation.OrderStates;
import bouquet.shared.Actor;
import bouquet.shared.Refusal;
import bouquet.stockplanning.StockPlanning;
import bouquet.testing.Fixtures;
import bouquet.testing.TestDatabase;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u7")
@DisplayName("結束（BR40.2 から BR40.5、AC7.2.1 から AC7.2.4）")
class BundlingTest {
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
    var request = OrderCase.request(UUID.randomUUID().toString(), "PR1", OrderCase.DELIVERY);
    return ordering.confirmOrder(orders.customer(), request).value().order();
  }

  private List<Order> acceptedOrders(int count) {
    var made = new ArrayList<Order>();
    IntStream.range(0, count).forEach(i -> made.add(accepted()));
    return made;
  }

  private static BundlingTarget target(Order order) {
    return new BundlingTarget(order.orderNumber(), order.version());
  }

  private static List<BundlingTarget> targets(List<Order> list) {
    return list.stream().map(BundlingTest::target).toList();
  }

  private void today() {
    orders.clock.set(SHIP_DAY);
  }

  private String fingerprint() {
    return orders
        .owner()
        .sql(
            """
            SELECT (SELECT coalesce(string_agg(lot_id || ':' || remaining_quantity || ':' || version, ',' ORDER BY lot_id), '') FROM stock_lot)
              || '|' || (SELECT count(*) FROM stock_change)
              || '|' || (SELECT count(*) FROM planned_use)
              || '|' || (SELECT coalesce(string_agg(order_number || status || version, ',' ORDER BY order_number), '') FROM shop_order)
              || '|' || (SELECT count(*) FROM operation_entry)
            """)
        .query(String.class)
        .single();
  }

  // ---- 正常 ----

  @Test
  @DisplayName("選んだ受注が結束済みになり、入荷分が減り、使用予定が消え、操作の記録が 1 件ずつ残る")
  void bundlesSelectedOrders() {
    var made = acceptedOrders(2);
    today();

    var result = ordering.bundleOrders(STAFF, targets(made));

    assertThat(result.isDone()).isTrue();
    assertThat(result.value()).extracting(Order::status).containsOnly(OrderStates.BUNDLED);
    assertThat(result.value())
        .extracting(Order::version)
        .containsOnly(made.getFirst().version() + 1);
    assertThat(orders.count("SELECT remaining_quantity FROM stock_lot WHERE lot_id = 'L-BA001'"))
        .isEqualTo(8);
    assertThat(
            orders.count(
                "SELECT count(*) FROM stock_change WHERE kind = 'bundled' AND order_number IS NOT NULL"))
        .isEqualTo(4);
    assertThat(orders.count("SELECT count(*) FROM planned_use")).isZero();
    assertThat(
            orders.count(
                "SELECT count(*) FROM operation_entry WHERE operation_kind = 'order.bundled'"))
        .isEqualTo(2);
    assertThat(
            orders.count(
                "SELECT count(*) FROM stock_lot l WHERE l.received_quantity - l.remaining_quantity"
                    + " <> coalesce((SELECT sum(-c.quantity) FROM stock_change c WHERE c.lot_id = l.lot_id AND c.kind = 'bundled'), 0)"))
        .as("不変条件")
        .isZero();
  }

  @Test
  @DisplayName("結束で、受注の商品、価格、写した構成、届け日、出荷日、個人情報は変わらない")
  void keepsOrderFacts() {
    var made = accepted();
    today();
    var before = ordering.getOrder(STAFF, made.orderNumber()).value();

    var after = ordering.bundleOrders(STAFF, List.of(target(made))).value().getFirst();

    assertThat(after)
        .usingRecursiveComparison()
        .ignoringFields("status", "version")
        .isEqualTo(before);
  }

  @Test
  @DisplayName("操作の記録に、氏名、住所、電話番号、メッセージを残さない")
  void logsNoPersonalData() {
    var made = accepted();
    today();

    ordering.bundleOrders(STAFF, List.of(target(made))).value();

    var content =
        orders
            .owner()
            .sql(
                "SELECT string_agg(content || coalesce(personal_content, ''), ' ') FROM operation_entry")
            .query(String.class)
            .single();
    assertThat(content).doesNotContain("届け先 花子", "東京都", "03-1234", "おめでとう");
  }

  // ---- 断り ----

  @Test
  @DisplayName("同じ版の 2 回目は changed-by-other で、在庫も記録も増えない")
  void secondSubmissionIsRefused() {
    var made = accepted();
    today();
    var targets = List.of(target(made));
    ordering.bundleOrders(STAFF, targets).value();
    var before = fingerprint();

    var second = ordering.bundleOrders(STAFF, targets);

    assertThat(second.refusal().reason()).isEqualTo(Refusal.CHANGED_BY_OTHER);
    assertThat(fingerprint()).isEqualTo(before);
  }

  @Test
  @DisplayName("結束済みの受注は transition-not-allowed（今の状態つき）")
  void refusesNotAccepted() {
    var made = accepted();
    today();
    var bundled = ordering.bundleOrders(STAFF, List.of(target(made))).value().getFirst();

    var again = ordering.bundleOrders(STAFF, List.of(target(bundled)));

    assertThat(again.refusal().reason()).isEqualTo(Ordering.TRANSITION_NOT_ALLOWED);
    assertThat(again.refusal().details()).isEqualTo(OrderStates.BUNDLED);
  }

  @Test
  @DisplayName("出荷日が今日でない受注は、過ぎたとき date-passed、まだのとき not-yet")
  void separatesDatePassedAndNotYet() {
    var made = accepted();
    var before = fingerprint();

    assertThat(ordering.bundleOrders(STAFF, List.of(target(made))).refusal().reason())
        .isEqualTo("not-yet");
    orders.clock.set("2026-04-03T00:15:00Z");
    assertThat(ordering.bundleOrders(STAFF, List.of(target(made))).refusal().reason())
        .isEqualTo("date-passed");
    assertThat(fingerprint()).isEqualTo(before);
  }

  @Test
  @DisplayName("日本時間の 23:59 に開いた指示で、0:00 を過ぎてから結束すると date-passed")
  void refusesAcrossMidnight() {
    var made = accepted();
    orders.clock.set("2026-04-02T14:59:00Z");
    assertThat(
            ordering.getBundlingInstruction(STAFF, LocalDate.parse("2026-04-02")).value().today())
        .isTrue();
    orders.clock.set("2026-04-02T15:00:00Z");

    var result = ordering.bundleOrders(STAFF, List.of(target(made)));

    assertThat(result.refusal().reason()).isEqualTo("date-passed");
  }

  @Test
  @DisplayName("材料が足りない受注を選ぶと、全部を断り、足りない単品と本数を示す。足りる受注だけなら通る")
  void refusesWhenMaterialsShort() {
    var made = acceptedOrders(2);
    today();
    orders.owner().sql("UPDATE stock_lot SET remaining_quantity = 1").update();
    var before = fingerprint();

    var both = ordering.bundleOrders(STAFF, targets(made));

    assertThat(both.refusal().reason()).isEqualTo(StockPlanning.MATERIALS_NOT_AVAILABLE);
    assertThat(both.refusal().details().toString()).contains(made.get(1).orderNumber(), "BA001");
    assertThat(fingerprint()).isEqualTo(before);

    var first = ordering.bundleOrders(STAFF, List.of(target(made.getFirst())));
    assertThat(first.isDone()).isTrue();
  }

  @Test
  @DisplayName("選ばなかった受注の分を採らず、指示の割り当てと確定の割り当てが一致する")
  void allocationMatchesInstruction() {
    var made = acceptedOrders(3);
    today();
    var instruction = ordering.getBundlingInstruction(STAFF, LocalDate.parse("2026-04-02")).value();
    var plannedUse =
        instruction.lotUses().stream().mapToInt(BundlingInstruction.LotUse::quantity).sum();

    ordering.bundleOrders(STAFF, List.of(target(made.get(2)))).value();

    assertThat(plannedUse).isEqualTo(6);
    assertThat(orders.count("SELECT remaining_quantity FROM stock_lot WHERE lot_id = 'L-BA001'"))
        .isEqualTo(9);
    assertThat(orders.count("SELECT count(*) FROM shop_order WHERE status = 'accepted'"))
        .isEqualTo(2);
  }

  @Test
  @DisplayName("0 件、上限 + 1 件、重なり、形の誤りは invalid-input。ない受注は not-found")
  void refusesInvalidInput() {
    var made = accepted();
    today();

    assertThat(ordering.bundleOrders(STAFF, List.of()).refusal().reason())
        .isEqualTo(Refusal.INVALID_INPUT);
    var tooMany =
        IntStream.rangeClosed(1, 101)
            .mapToObj(n -> new BundlingTarget("O%06d".formatted(n), 1))
            .toList();
    assertThat(ordering.bundleOrders(STAFF, tooMany).refusal().reason())
        .isEqualTo(Refusal.INVALID_INPUT);
    assertThat(ordering.bundleOrders(STAFF, List.of(target(made), target(made))).refusal().reason())
        .isEqualTo(Refusal.INVALID_INPUT);
    assertThat(ordering.bundleOrders(STAFF, List.of(new BundlingTarget("x", 1))).refusal().reason())
        .isEqualTo(Refusal.INVALID_INPUT);
    assertThat(
            ordering
                .bundleOrders(STAFF, List.of(new BundlingTarget("O999999", 1)))
                .refusal()
                .reason())
        .isEqualTo(Refusal.NOT_FOUND);
  }

  @Test
  @DisplayName("得意先の ID と、ログインなしは、全部断る")
  void staffOnly() {
    var made = accepted();
    today();

    assertThat(ordering.bundleOrders(orders.customer(), List.of(target(made))).refusal().reason())
        .isEqualTo(Refusal.NOT_LOGGED_IN);
    assertThat(
            ordering
                .getBundlingInstruction(orders.customer(), LocalDate.parse("2026-04-02"))
                .refusal()
                .reason())
        .isEqualTo(Refusal.NOT_LOGGED_IN);
  }

  @Test
  @DisplayName("社内の入口 7 つは、得意先の ID と、システムの ID（担当者でない）を、何も変えずに断る")
  void everyStaffEntryRefusesNonStaff() {
    var made = accepted();
    today();
    var before = fingerprint();
    var day = LocalDate.parse("2026-04-02");
    var month = java.time.YearMonth.parse("2026-04");

    for (var actor : List.of(orders.customer(), Actor.system("check"))) {
      assertThat(ordering.getBundlingInstruction(actor, day).refusal().reason())
          .isEqualTo(Refusal.NOT_LOGGED_IN);
      assertThat(ordering.bundleOrders(actor, List.of(target(made))).refusal().reason())
          .isEqualTo(Refusal.NOT_LOGGED_IN);
      assertThat(ordering.shipOrders(actor, List.of(target(made))).refusal().reason())
          .isEqualTo(Refusal.NOT_LOGGED_IN);
      assertThat(
              ordering
                  .markCouldNotShip(actor, made.orderNumber(), made.version())
                  .refusal()
                  .reason())
          .isEqualTo(Refusal.NOT_LOGGED_IN);
      assertThat(ordering.countCouldNotShipByMonth(actor, month, month).refusal().reason())
          .isEqualTo(Refusal.NOT_LOGGED_IN);
      assertThat(ordering.listCouldNotShipOfMonth(actor, month).refusal().reason())
          .isEqualTo(Refusal.NOT_LOGGED_IN);
      assertThat(ordering.listBundledOrders(actor, day).refusal().reason())
          .isEqualTo(Refusal.NOT_LOGGED_IN);
    }
    assertThat(fingerprint()).isEqualTo(before);
  }

  // ---- 全部かゼロ ----

  @Test
  @DisplayName("2 件目の操作の記録で失敗を差し込むと、全部が前のままで、外すと同じ入力で成功する")
  void allOrNothing() {
    var made = acceptedOrders(2);
    today();
    var before = fingerprint();
    orders
        .owner()
        .sql(
            """
            CREATE OR REPLACE FUNCTION inject_failure() RETURNS trigger AS $$
            BEGIN
              IF (SELECT count(*) FROM operation_entry WHERE operation_kind = 'order.bundled') >= 1 THEN
                RAISE EXCEPTION 'injected';
              END IF;
              RETURN NEW;
            END $$ LANGUAGE plpgsql
            """)
        .update();
    orders
        .owner()
        .sql(
            "CREATE TRIGGER inject BEFORE INSERT ON operation_entry FOR EACH ROW"
                + " WHEN (NEW.operation_kind = 'order.bundled') EXECUTE FUNCTION inject_failure()")
        .update();

    assertThatThrownBy(() -> ordering.bundleOrders(STAFF, targets(made)))
        .hasMessageContaining("injected");
    assertThat(fingerprint()).isEqualTo(before);

    orders.owner().sql("DROP TRIGGER inject ON operation_entry").update();
    assertThat(ordering.bundleOrders(STAFF, targets(made)).isDone()).isTrue();
  }

  @org.junit.jupiter.params.ParameterizedTest(name = "{0} の失敗でも全部が前のまま")
  @org.junit.jupiter.params.provider.CsvSource({
    "stock_lot,UPDATE,",
    "stock_change,INSERT,",
    "planned_use,DELETE,",
    "shop_order,UPDATE,bundled"
  })
  @DisplayName("取引の段（入荷分、在庫の増減、使用予定、受注）ごとに失敗を差し込んでも、5 つの表が前と同じで、外すと同じ入力で成功する（P の段）")
  void rollsBackAtEachStage(String table, String event, String status) {
    var made = acceptedOrders(2);
    today();
    var before = fingerprint();
    var raiseWhen =
        status == null
            ? "(SELECT count(*) FROM stock_change WHERE kind = 'bundled') >= 1"
            : "(SELECT count(*) FROM shop_order WHERE status = 'bundled') >= 1";
    var rowWhen = status == null ? "" : " WHEN (NEW.status = 'bundled')";
    var row = event.equals("DELETE") ? "OLD" : "NEW";
    orders
        .owner()
        .sql(
            "CREATE OR REPLACE FUNCTION inject_stage_failure() RETURNS trigger AS $$ BEGIN IF "
                + raiseWhen
                + " THEN RAISE EXCEPTION 'injected-stage'; END IF; RETURN "
                + row
                + "; END $$ LANGUAGE plpgsql")
        .update();
    orders
        .owner()
        .sql(
            "CREATE TRIGGER inject_stage BEFORE "
                + event
                + " ON "
                + table
                + " FOR EACH ROW"
                + rowWhen
                + " EXECUTE FUNCTION inject_stage_failure()")
        .update();

    try {
      assertThatThrownBy(() -> ordering.bundleOrders(STAFF, targets(made)))
          .hasMessageContaining("injected-stage");
      assertThat(fingerprint()).isEqualTo(before);
    } finally {
      orders.owner().sql("DROP TRIGGER inject_stage ON " + table).update();
    }
    assertThat(ordering.bundleOrders(STAFF, targets(made)).isDone()).isTrue();
  }

  @Test
  @DisplayName("入荷分の残りを減らした後の失敗（使用予定の削除）でも、全部が前のまま")
  void rollsBackAfterLotUpdate() {
    var made = accepted();
    today();
    var before = fingerprint();
    orders
        .owner()
        .sql(
            """
            CREATE OR REPLACE FUNCTION inject_failure() RETURNS trigger AS $$
            BEGIN RAISE EXCEPTION 'injected-delete'; END $$ LANGUAGE plpgsql
            """)
        .update();
    orders
        .owner()
        .sql(
            "CREATE TRIGGER inject BEFORE DELETE ON planned_use FOR EACH ROW"
                + " EXECUTE FUNCTION inject_failure()")
        .update();

    try {
      assertThatThrownBy(() -> ordering.bundleOrders(STAFF, List.of(target(made))))
          .hasMessageContaining("injected-delete");
      assertThat(fingerprint()).isEqualTo(before);
    } finally {
      orders.owner().sql("DROP TRIGGER inject ON planned_use").update();
    }
  }

  @Test
  @DisplayName("取引の外から入荷分を消費しようとすると、内部の失敗にする")
  void consumeNeedsTransaction() {
    var planning = orders.app.get(StockPlanning.class);

    assertThatThrownBy(() -> planning.consumeLotsForBundling(STAFF, "O000001", List.of()))
        .isInstanceOf(IllegalStateException.class);
  }
}
