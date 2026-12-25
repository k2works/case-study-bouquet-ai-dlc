package bouquet.ordering;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bouquet.ordering.calculation.DeliveryChangeOutcome;
import bouquet.shared.Actor;
import bouquet.shared.Refusal;
import bouquet.testing.Fixtures;
import bouquet.testing.TestDatabase;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u6")
@DisplayName("届け日の変更と取り消し（BR36.1 から BR38.2、BR39.1、BR39.2）")
class DeliveryChangeTest {
  private static final Actor STAFF = Actor.staff("sato", false);
  private static final LocalDate NEW_DATE = LocalDate.parse("2026-04-04");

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
    return acceptedFor(OrderCase.DELIVERY);
  }

  private Order acceptedFor(LocalDate delivery) {
    var request = OrderCase.request(UUID.randomUUID().toString(), "PR1", delivery);
    return ordering.confirmOrder(orders.customer(), request).value().order();
  }

  /** 在庫が空でも、発注の最短（今日 + 2 日の入荷）に間に合う日より早い届け日。 */
  private static final LocalDate TOO_EARLY = OrderCase.DELIVERY;

  /** 在庫が空でも、発注が間に合う届け日。 */
  private static final LocalDate LATER = LocalDate.parse("2026-04-06");

  /** 在庫を空にする。発注が間に合わない近い日は、受けられなくなる。 */
  private void emptyStock() {
    orders.owner().sql("UPDATE stock_lot SET remaining_quantity = 0").update();
  }

  private String text(String sql, String number) {
    return orders.owner().sql(sql).param("n", number).query(String.class).optional().orElse("");
  }

  // ---- 確かめ ----

  @Test
  @DisplayName("確かめ: 変えられる日は CHANGEABLE で、何も変えない。版を示す")
  void checksChangeable() {
    var order = accepted();

    var check = ordering.checkDeliveryChange(STAFF, order.orderNumber(), NEW_DATE).value();

    assertThat(check.outcome()).isEqualTo(DeliveryChangeOutcome.CHANGEABLE);
    assertThat(check.orderVersion()).isEqualTo(order.version());
    assertThat(check.currentDeliveryDate()).isEqualTo(OrderCase.DELIVERY);
    assertThat(ordering.getOrder(STAFF, order.orderNumber()).value().deliveryDate())
        .isEqualTo(OrderCase.DELIVERY);
    assertThat(orders.count("SELECT count(*) FROM order_delivery_change")).isZero();
  }

  @Test
  @DisplayName("確かめ: 材料が間に合わない日は NOT_CHANGEABLE で、不足と近い日（今の日を除く）を示す")
  void checksNotChangeableWithNearDates() {
    var order = acceptedFor(LATER);
    emptyStock();

    var check = ordering.checkDeliveryChange(STAFF, order.orderNumber(), TOO_EARLY).value();

    assertThat(check.outcome()).isEqualTo(DeliveryChangeOutcome.NOT_CHANGEABLE);
    assertThat(check.blockers()).isNotEmpty();
    assertThat(check.nearDates()).hasSizeBetween(1, 3);
    assertThat(check.nearDates()).extracting(NearDate::deliveryDate).doesNotContain(LATER);
  }

  @Test
  @DisplayName("確かめ: 範囲の外、同じ日、受付済みでない受注は、判定せずに結果の種類で返す")
  void checksPrechecks() {
    var order = accepted();

    assertThat(
            ordering
                .checkDeliveryChange(STAFF, order.orderNumber(), LocalDate.parse("2026-04-02"))
                .value()
                .outcome())
        .isEqualTo(DeliveryChangeOutcome.OUT_OF_RANGE);
    assertThat(
            ordering
                .checkDeliveryChange(STAFF, order.orderNumber(), OrderCase.DELIVERY)
                .value()
                .outcome())
        .isEqualTo(DeliveryChangeOutcome.SAME_DATE);
    ordering.cancelOrder(STAFF, order.orderNumber(), order.version()).value();
    assertThat(ordering.checkDeliveryChange(STAFF, order.orderNumber(), NEW_DATE).value().outcome())
        .isEqualTo(DeliveryChangeOutcome.NOT_ACCEPTED);
  }

  @Test
  @DisplayName("確かめ: ない受注は not-found")
  void checksMissingOrder() {
    assertThat(ordering.checkDeliveryChange(STAFF, "O999999", NEW_DATE).refusal().reason())
        .isEqualTo(Refusal.NOT_FOUND);
  }

  @Test
  @DisplayName("近い日の案内: 今の日を除き、最大 3 つ")
  void suggestsNearDates() {
    var order = accepted();

    var near = ordering.suggestNearDates(STAFF, order.orderNumber(), OrderCase.DELIVERY).value();

    assertThat(near).hasSize(3);
    assertThat(near).extracting(NearDate::deliveryDate).doesNotContain(OrderCase.DELIVERY);
  }

  // ---- 変更 ----

  @Test
  @DisplayName("変更: 届け日、出荷日、版 +1、使用予定の出荷日、履歴 1 行、操作の記録 1 件が、同時にそろう")
  void changesDeliveryDate() {
    var order = accepted();

    var changed =
        ordering.changeDeliveryDate(STAFF, order.orderNumber(), NEW_DATE, order.version());

    var after = changed.value();
    assertThat(after.deliveryDate()).isEqualTo(NEW_DATE);
    assertThat(after.shipDate()).isEqualTo(NEW_DATE.minusDays(1));
    assertThat(after.version()).isEqualTo(order.version() + 1);
    assertThat(after.status()).isEqualTo("accepted");
    assertThat(orders.count("SELECT count(*) FROM planned_use WHERE ship_date = '2026-04-03'"))
        .isEqualTo(2);
    var history = ordering.listDeliveryChanges(STAFF, order.orderNumber()).value();
    assertThat(history).hasSize(1);
    assertThat(history.getFirst().changeNo()).isEqualTo(1);
    assertThat(history.getFirst().previousDeliveryDate()).isEqualTo(OrderCase.DELIVERY);
    assertThat(history.getFirst().newDeliveryDate()).isEqualTo(NEW_DATE);
    assertThat(history.getFirst().staffId()).isEqualTo("sato");
    assertThat(
            orders.count(
                "SELECT count(*) FROM operation_entry WHERE operation_kind ="
                    + " 'order.delivery-date-changed' AND staff_id = 'sato'"))
        .isEqualTo(1);
    var content =
        text(
            "SELECT content || coalesce(personal_content, '') FROM operation_entry"
                + " WHERE order_number = :n",
            order.orderNumber());
    assertThat(content).doesNotContain("届け先").doesNotContain("東京都").doesNotContain("贈り主");
  }

  @Test
  @DisplayName("変更: 何度でも変えられ、履歴は通し番号で続き、前の日が前回の新しい日になる")
  void changesRepeatedly() {
    var order = accepted();
    var first = ordering.changeDeliveryDate(STAFF, order.orderNumber(), NEW_DATE, order.version());
    var second =
        ordering.changeDeliveryDate(
            STAFF, order.orderNumber(), OrderCase.DELIVERY, first.value().version());

    assertThat(second.value().deliveryDate()).isEqualTo(OrderCase.DELIVERY);
    var history = ordering.listDeliveryChanges(STAFF, order.orderNumber()).value();
    assertThat(history).extracting(OrderDeliveryChange::changeNo).containsExactly(2, 1);
    assertThat(history.getFirst().previousDeliveryDate()).isEqualTo(NEW_DATE);
    assertThat(ordering.deliveryChangeGaps()).isEmpty();
  }

  @Test
  @DisplayName("変更: 材料が間に合わない日は materials-not-available で、何も変わらない")
  void refusesWhenMaterialsAreShort() {
    var order = acceptedFor(LATER);
    emptyStock();

    var result =
        ordering.changeDeliveryDate(STAFF, order.orderNumber(), TOO_EARLY, order.version());

    assertThat(result.refusal().reason()).isEqualTo("materials-not-available");
    var same = ordering.getOrder(STAFF, order.orderNumber()).value();
    assertThat(same).isEqualTo(order);
    assertThat(orders.count("SELECT count(*) FROM order_delivery_change")).isZero();
    assertThat(orders.count("SELECT count(*) FROM planned_use WHERE ship_date = '2026-04-05'"))
        .isEqualTo(2);
    assertThat(orders.count("SELECT count(*) FROM operation_entry")).isZero();
  }

  @Test
  @DisplayName("変更: 範囲の外は out-of-range、同じ日は invalid-input、取り消し済みは transition-not-allowed")
  void refusesInvalid() {
    var order = accepted();

    assertThat(
            ordering
                .changeDeliveryDate(
                    STAFF, order.orderNumber(), LocalDate.parse("2026-04-02"), order.version())
                .refusal()
                .reason())
        .isEqualTo("out-of-range");
    assertThat(
            ordering
                .changeDeliveryDate(STAFF, order.orderNumber(), OrderCase.DELIVERY, order.version())
                .refusal()
                .reason())
        .isEqualTo("invalid-input");
    var cancelled = ordering.cancelOrder(STAFF, order.orderNumber(), order.version()).value();
    assertThat(
            ordering
                .changeDeliveryDate(STAFF, order.orderNumber(), NEW_DATE, cancelled.version())
                .refusal()
                .reason())
        .isEqualTo("transition-not-allowed");
  }

  @Test
  @DisplayName("変更: 古い版は changed-by-other で、何も変えない")
  void refusesStaleVersion() {
    var order = accepted();
    ordering.changeDeliveryDate(STAFF, order.orderNumber(), NEW_DATE, order.version()).value();

    var again =
        ordering.changeDeliveryDate(
            STAFF, order.orderNumber(), LocalDate.parse("2026-04-05"), order.version());

    assertThat(again.refusal().reason()).isEqualTo(Refusal.CHANGED_BY_OTHER);
    assertThat(orders.count("SELECT count(*) FROM order_delivery_change")).isEqualTo(1);
  }

  @Test
  @DisplayName("得意先とログインなしは、5 つの入口のどれも断られ、何も変わらない")
  void refusesNonStaff() {
    var order = accepted();
    var customer = orders.customer();
    var system = Actor.system("test");

    for (var actor : new Actor[] {customer, system}) {
      assertThat(
              ordering.checkDeliveryChange(actor, order.orderNumber(), NEW_DATE).refusal().reason())
          .isEqualTo(Refusal.NOT_LOGGED_IN);
      assertThat(ordering.suggestNearDates(actor, order.orderNumber(), NEW_DATE).refusal().reason())
          .isEqualTo(Refusal.NOT_LOGGED_IN);
      assertThat(ordering.listDeliveryChanges(actor, order.orderNumber()).refusal().reason())
          .isEqualTo(Refusal.NOT_LOGGED_IN);
      assertThat(
              ordering
                  .changeDeliveryDate(actor, order.orderNumber(), NEW_DATE, order.version())
                  .refusal()
                  .reason())
          .isEqualTo(Refusal.NOT_LOGGED_IN);
      assertThat(
              ordering.cancelOrder(actor, order.orderNumber(), order.version()).refusal().reason())
          .isEqualTo(Refusal.NOT_LOGGED_IN);
    }
    assertThat(ordering.getOrder(STAFF, order.orderNumber()).value()).isEqualTo(order);
  }

  // ---- 取り消し ----

  @Test
  @DisplayName("取り消し: 状態が取り消しになり、使用予定が消え、操作の記録は注文番号だけを内容にする")
  void cancels() {
    var order = accepted();

    var result = ordering.cancelOrder(STAFF, order.orderNumber(), order.version());

    assertThat(result.value().status()).isEqualTo("cancelled");
    assertThat(orders.count("SELECT count(*) FROM planned_use")).isZero();
    assertThat(
            text(
                "SELECT content FROM operation_entry WHERE order_number = :n"
                    + " AND operation_kind = 'order.cancelled'",
                order.orderNumber()))
        .isEqualTo("注文を取り消し");
  }

  @Test
  @DisplayName("取り消し: 出荷日を過ぎた受付済みも取り消せる。二重の取り消しの 2 回目は changed-by-other")
  void cancelsAfterShipDateAndOnlyOnce() {
    var order = accepted();
    orders.clock.set("2026-04-05T00:15:00Z");

    var first = ordering.cancelOrder(STAFF, order.orderNumber(), order.version());
    var second = ordering.cancelOrder(STAFF, order.orderNumber(), order.version());

    assertThat(first.isDone()).isTrue();
    assertThat(second.refusal().reason()).isEqualTo(Refusal.CHANGED_BY_OTHER);
  }

  @Test
  @DisplayName("取り消し: 受付済みでない受注は transition-not-allowed")
  void refusesToCancelNonAccepted() {
    var order = accepted();
    var cancelled = ordering.cancelOrder(STAFF, order.orderNumber(), order.version()).value();

    var again = ordering.cancelOrder(STAFF, order.orderNumber(), cancelled.version());

    assertThat(again.refusal().reason()).isEqualTo("transition-not-allowed");
  }

  // ---- 単品の集合の確かめ ----

  @Test
  @DisplayName("押さえた単品と使用予定の単品が違うと、内部の失敗になり、変更も取り消しも全部戻る（lock-timeout ではない）")
  void rollsBackWhenItemSetsDiffer() {
    var order = accepted();
    orders.item("BA003", 10);
    orders
        .owner()
        .sql(
            "UPDATE planned_use SET item_code = 'BA003' WHERE order_number = :n"
                + " AND item_code = 'BA002'")
        .param("n", order.orderNumber())
        .update();

    assertThatThrownBy(() ->
            ordering.changeDeliveryDate(STAFF, order.orderNumber(), NEW_DATE, order.version()))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> ordering.cancelOrder(STAFF, order.orderNumber(), order.version()))
        .isInstanceOf(IllegalStateException.class);

    assertThat(ordering.getOrder(STAFF, order.orderNumber()).value()).isEqualTo(order);
    assertThat(orders.count("SELECT count(*) FROM planned_use")).isEqualTo(2);
    assertThat(orders.count("SELECT count(*) FROM order_delivery_change")).isZero();
    assertThat(orders.count("SELECT count(*) FROM operation_entry")).isZero();
  }

  // ---- 履歴のずれ ----

  @Test
  @DisplayName("履歴のずれ: 最新の新しい日が受注の届け日と違うと history-mismatch、番号が欠けると history-chain-broken")
  void detectsGaps() {
    var order = accepted();
    ordering.changeDeliveryDate(STAFF, order.orderNumber(), NEW_DATE, order.version()).value();
    assertThat(ordering.deliveryChangeGaps()).isEmpty();

    orders
        .owner()
        .sql("UPDATE shop_order SET delivery_date = '2026-04-08', ship_date = '2026-04-07'")
        .update();
    assertThat(ordering.deliveryChangeGaps())
        .containsExactly(new DeliveryChangeGap(order.orderNumber(), DeliveryChangeGap.MISMATCH));

    orders
        .owner()
        .sql("UPDATE shop_order SET delivery_date = '2026-04-04', ship_date = '2026-04-03'")
        .update();
    orders.owner().sql("UPDATE order_delivery_change SET change_no = 3").update();
    assertThat(ordering.deliveryChangeGaps())
        .containsExactly(
            new DeliveryChangeGap(order.orderNumber(), DeliveryChangeGap.CHAIN_BROKEN));
  }
}
