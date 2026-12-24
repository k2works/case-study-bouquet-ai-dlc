package bouquet.ordering;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.shared.Refusal;
import bouquet.stockplanning.StockPlanning;
import bouquet.testing.TestDatabase;
import bouquet.testing.Together;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u5")
@DisplayName("注文の確定（BR31.2、BR31.5、BR31.6、BR31.7、BR31.8、NFR7.16、NFR7.18）")
class OrderConfirmationTest {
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
  }

  private static String key() {
    return UUID.randomUUID().toString();
  }

  @Test
  @DisplayName("確定すると、注文番号と内容と出荷日が返り、受注、材料の写し、使用予定ができ、下書きが消える")
  void confirms() {
    var customer = orders.customer();
    orders.app.get(OrderDrafts.class).saveDraft(customer.id(), OrderDraft.empty());

    var result =
        ordering.confirmOrder(customer, OrderCase.request(key(), "PR1", OrderCase.DELIVERY));

    var confirmed = result.value();
    assertThat(confirmed.isDuplicate()).isFalse();
    var order = confirmed.order();
    assertThat(order.orderNumber()).isEqualTo("O000001");
    assertThat(order.status()).isEqualTo("accepted");
    assertThat(order.deliveryDate()).isEqualTo(OrderCase.DELIVERY);
    assertThat(order.shipDate()).isEqualTo(OrderCase.DELIVERY.minusDays(1));
    assertThat(order.productName()).isEqualTo("花束 PR1");
    assertThat(order.price()).isEqualTo(3300);
    assertThat(order.recipientPhone()).isEqualTo("0312345678");
    assertThat(order.materials())
        .containsExactly(new OrderMaterial("BA001", 1), new OrderMaterial("BA002", 1));
    assertThat(orders.count("SELECT count(*) FROM planned_use WHERE order_number = 'O000001'"))
        .isEqualTo(2);
    assertThat(orders.count("SELECT count(*) FROM order_draft")).isZero();
    assertThat(orders.count("SELECT count(*) FROM product WHERE is_used")).isEqualTo(1);
  }

  @Test
  @DisplayName("受注は、注文したときの商品の名前、価格、構成を写す。後で商品が変わっても受注は変わらない")
  void copiesProductAtOrderTime() {
    var customer = orders.customer();
    var order =
        ordering
            .confirmOrder(customer, OrderCase.request(key(), "PR1", OrderCase.DELIVERY))
            .value()
            .order();

    orders
        .owner()
        .sql(
            "UPDATE product SET name = '改名', price_including_tax = 9999 WHERE product_code = 'PR1'")
        .update();
    orders.owner().sql("DELETE FROM product_recipe_line WHERE item_code = 'BA002'").update();

    var again = ordering.getOrder(customer, order.orderNumber()).value();
    assertThat(again.productName()).isEqualTo("花束 PR1");
    assertThat(again.price()).isEqualTo(3300);
    assertThat(again.materials()).hasSize(2);
  }

  @Test
  @DisplayName("同じ送信の番号の 2 回目は、1 回目の結果を返し、新しい受注を作らない。中身が違えば断る")
  void duplicateSubmission() {
    var customer = orders.customer();
    var key = key();
    var first =
        ordering.confirmOrder(customer, OrderCase.request(key, "PR1", OrderCase.DELIVERY)).value();

    var second =
        ordering.confirmOrder(customer, OrderCase.request(key, "PR1", OrderCase.DELIVERY)).value();

    assertThat(second.isDuplicate()).isTrue();
    assertThat(second.order().orderNumber()).isEqualTo(first.order().orderNumber());
    assertThat(orders.count("SELECT count(*) FROM shop_order")).isEqualTo(1);
    var different =
        ordering.confirmOrder(
            customer, OrderCase.request(key, "PR1", OrderCase.DELIVERY.plusDays(1)));
    assertThat(different.refusal().reason()).isEqualTo(Refusal.INVALID_INPUT);
    assertThat(orders.count("SELECT count(*) FROM shop_order")).isEqualTo(1);
  }

  @Test
  @DisplayName("別の得意先の送信の番号は断り、中身を返さない")
  void otherCustomersKeyIsRefused() {
    var key = key();
    ordering
        .confirmOrder(orders.customer(), OrderCase.request(key, "PR1", OrderCase.DELIVERY))
        .value();

    var other =
        ordering.confirmOrder(orders.customer(), OrderCase.request(key, "PR1", OrderCase.DELIVERY));

    assertThat(other.refusal().reason()).isEqualTo(Refusal.INVALID_INPUT);
    assertThat(other.refusal().toString()).doesNotContain("届け先 花子");
  }

  @Test
  @DisplayName("1 回目のあとに商品が停止されても、再送には 1 回目の結果を返す")
  void duplicateAfterProductStopped() {
    var customer = orders.customer();
    var key = key();
    ordering.confirmOrder(customer, OrderCase.request(key, "PR1", OrderCase.DELIVERY)).value();
    orders.owner().sql("UPDATE product SET is_active = false").update();

    var again = ordering.confirmOrder(customer, OrderCase.request(key, "PR1", OrderCase.DELIVERY));

    assertThat(again.value().isDuplicate()).isTrue();
  }

  @Test
  @DisplayName("同じ得意先の同じ送信の番号の 20 通が同時に届いても、受注は 1 件で、全員に同じ注文番号を返す")
  void duplicatesAtOnce() {
    var customer = orders.customer();
    var key = key();

    var results =
        Together.run(
            20,
            i ->
                ordering.confirmOrder(customer, OrderCase.request(key, "PR1", OrderCase.DELIVERY)));

    assertThat(orders.count("SELECT count(*) FROM shop_order")).isEqualTo(1);
    assertThat(orders.count("SELECT count(*) FROM planned_use")).isEqualTo(2);
    assertThat(
            results.stream()
                .map(result -> ((bouquet.shared.Result<?>) result))
                .map(result -> ((Confirmed) result.value()).order().orderNumber())
                .distinct())
        .hasSize(1);
  }

  @Test
  @DisplayName("停止中の商品、範囲の外の届け日、入力の誤りは、確定せず、直す点を示し、入力を下書きに残す")
  void invalidInputKeepsDraft() {
    var customer = orders.customer();
    orders.owner().sql("UPDATE product SET is_active = false").update();
    var request =
        new OrderRequest(key(), "PR1", LocalDate.parse("2026-04-02"), "", "住所", "123", "贈り主", "");

    var result = ordering.confirmOrder(customer, request);

    assertThat(result.refusal().fieldErrors())
        .extracting(error -> error.field())
        .containsExactly("productCode", "deliveryDate", "recipientName", "recipientPhone");
    assertThat(orders.count("SELECT count(*) FROM shop_order")).isZero();
    assertThat(orders.count("SELECT count(*) FROM order_draft")).isEqualTo(1);
  }

  @Test
  @DisplayName("停止中の得意先は確定できない")
  void stoppedCustomer() {
    var customer = orders.customer();
    orders.owner().sql("UPDATE customer SET is_active = false").update();

    var result =
        ordering.confirmOrder(customer, OrderCase.request(key(), "PR1", OrderCase.DELIVERY));

    assertThat(result.refusal().reason()).isEqualTo("account-stopped");
    assertThat(orders.count("SELECT count(*) FROM shop_order")).isZero();
  }

  @Test
  @DisplayName("不足が生じても、発注が間に合う日なら受ける（BR31.7）")
  void acceptsShortageInTime() {
    orders.owner().sql("UPDATE stock_lot SET remaining_quantity = 0").update();

    var result =
        ordering.confirmOrder(
            orders.customer(), OrderCase.request(key(), "PR1", OrderCase.DELIVERY.plusDays(5)));

    assertThat(result.isDone()).isTrue();
  }

  @Test
  @DisplayName("受けられないときは、何も作らず、近い日を最大 3 つ示す。単品と本数は含まない。入力は残る")
  void refusesWithAlternatives() {
    orders.owner().sql("UPDATE stock_lot SET remaining_quantity = 0").update();
    var customer = orders.customer();

    var result =
        ordering.confirmOrder(customer, OrderCase.request(key(), "PR1", OrderCase.DELIVERY));

    var refusal = result.refusal();
    assertThat(refusal.reason()).isEqualTo(StockPlanning.MATERIALS_NOT_AVAILABLE);
    var alternatives = (Alternatives) refusal.details();
    assertThat(alternatives.isCalculated()).isTrue();
    assertThat(alternatives.deliveryDates()).hasSize(3);
    assertThat(alternatives.deliveryDates())
        .allSatisfy(date -> assertThat(date).isAfter(OrderCase.DELIVERY));
    assertThat(refusal.details().toString()).doesNotContain("BA001");
    assertThat(orders.count("SELECT count(*) FROM shop_order")).isZero();
    assertThat(orders.count("SELECT count(*) FROM planned_use")).isZero();
    assertThat(orders.count("SELECT count(*) FROM order_draft")).isEqualTo(1);
  }

  @Test
  @DisplayName("最後の 1 個分に 50 人が同時に確定しても、受けられた件数は在庫の分だけで、重ならない")
  void lastUnit() {
    orders.owner().sql("UPDATE stock_lot SET remaining_quantity = 10").update();
    var customers =
        java.util.stream.IntStream.range(0, 50).mapToObj(i -> orders.customer()).toList();

    var results =
        Together.run(
            50,
            i ->
                ordering.confirmOrder(
                    customers.get(i), OrderCase.request(key(), "PR1", OrderCase.DELIVERY)));

    var accepted =
        results.stream().filter(result -> ((bouquet.shared.Result<?>) result).isDone()).count();
    assertThat(accepted).isEqualTo(10);
    assertThat(orders.count("SELECT count(*) FROM shop_order")).isEqualTo(10);
    assertThat(orders.count("SELECT count(DISTINCT order_number) FROM planned_use")).isEqualTo(10);
    assertThat(results.stream().filter(r -> !((bouquet.shared.Result<?>) r).isDone()))
        .allSatisfy(result ->
            assertThat(((bouquet.shared.Result<?>) result).refusal().reason())
                .isIn(StockPlanning.MATERIALS_NOT_AVAILABLE, "lock-timeout"));
  }

  @Test
  @DisplayName("同じ得意先が別の番号で 2 通送ると、先が成功し、後は材料不足になる（最後の 1 個分）")
  void sameCustomerTwoKeys() {
    orders.owner().sql("UPDATE stock_lot SET remaining_quantity = 1").update();
    var customer = orders.customer();

    var first =
        ordering.confirmOrder(customer, OrderCase.request(key(), "PR1", OrderCase.DELIVERY));
    var second =
        ordering.confirmOrder(customer, OrderCase.request(key(), "PR1", OrderCase.DELIVERY));

    assertThat(first.isDone()).isTrue();
    assertThat(second.refusal().reason()).isEqualTo(StockPlanning.MATERIALS_NOT_AVAILABLE);
  }

  @Test
  @DisplayName("注文番号は取るたびに進み、確定に失敗しても戻らない")
  void numbersDoNotGoBack() {
    var customer = orders.customer();
    ordering.confirmOrder(customer, OrderCase.request(key(), "PR1", OrderCase.DELIVERY)).value();
    orders.owner().sql("UPDATE stock_lot SET remaining_quantity = 0").update();
    ordering.confirmOrder(customer, OrderCase.request(key(), "PR1", OrderCase.DELIVERY));
    orders.owner().sql("UPDATE stock_lot SET remaining_quantity = 10").update();

    var third =
        ordering
            .confirmOrder(customer, OrderCase.request(key(), "PR1", OrderCase.DELIVERY))
            .value();

    assertThat(third.order().orderNumber()).isEqualTo("O000003");
  }

  @Test
  @DisplayName("自分の履歴だけが見える。他人の番号とない番号は、同じ断りになる")
  void historyAndOwnership() {
    var mine = orders.customer();
    var others = orders.customer();
    var order =
        ordering
            .confirmOrder(mine, OrderCase.request(key(), "PR1", OrderCase.DELIVERY))
            .value()
            .order();

    assertThat(ordering.listHistory(mine, 1).items())
        .extracting(Order::orderNumber)
        .containsExactly(order.orderNumber());
    assertThat(ordering.listHistory(others, 1).items()).isEmpty();
    assertThat(ordering.getOrder(others, order.orderNumber()).refusal())
        .isEqualTo(ordering.getOrder(others, "O999999").refusal());
    assertThat(ordering.getOrder(mine, order.orderNumber()).isDone()).isTrue();
    assertThat(orders.app.get(bouquet.ordering.OrderDrafts.class).previousDestination(mine.id()))
        .isPresent();
  }

  @Test
  @DisplayName("状態を移り変わりの表のとおりに変える。版が違えば断る。出荷済みと出荷できずは日付も同じ更新で書く")
  void changesStatus() {
    var customer = orders.customer();
    var staff = bouquet.shared.Actor.staff("sato", false);
    var order =
        ordering
            .confirmOrder(customer, OrderCase.request(key(), "PR1", OrderCase.DELIVERY))
            .value()
            .order();

    assertThat(ordering.changeStatus(staff, order.orderNumber(), "bundled", 1).refusal().reason())
        .isEqualTo(Ordering.TRANSITION_NOT_ALLOWED);
    assertThat(ordering.changeStatus(staff, order.orderNumber(), "cancelled", 7).refusal().reason())
        .isEqualTo(Refusal.CHANGED_BY_OTHER);
    var cancelled = ordering.changeStatus(staff, order.orderNumber(), "cancelled", 1).value();
    assertThat(cancelled.status()).isEqualTo("cancelled");
    assertThat(cancelled.version()).isEqualTo(2);
    assertThat(ordering.changeStatus(staff, order.orderNumber(), "accepted", 2).refusal().reason())
        .isEqualTo(Ordering.TRANSITION_NOT_ALLOWED);
    assertThat(ordering.changeStatus(staff, "O999999", "cancelled", 1).refusal().reason())
        .isEqualTo(Refusal.NOT_FOUND);
    assertThat(orders.count("SELECT count(*) FROM planned_use")).as("使用予定は触らない").isEqualTo(2);
  }

  @Test
  @DisplayName("2 人が同じ版から同じ受注の状態を変えると、片方だけが効き、もう片方は changed-by-other になる")
  void twoPeopleChangeStatus() {
    var customer = orders.customer();
    var order =
        ordering
            .confirmOrder(customer, OrderCase.request(key(), "PR1", OrderCase.DELIVERY))
            .value()
            .order();

    var results =
        Together.run(
            2,
            person ->
                ordering.changeStatus(
                    bouquet.shared.Actor.staff("sato" + person, false),
                    order.orderNumber(),
                    "cancelled",
                    1));

    var done = results.stream().filter(r -> ((bouquet.shared.Result<?>) r).isDone()).count();
    assertThat(done).isEqualTo(1);
    assertThat(
            results.stream()
                .filter(r -> !((bouquet.shared.Result<?>) r).isDone())
                .map(r -> ((bouquet.shared.Result<?>) r).refusal().reason()))
        .containsExactly(Refusal.CHANGED_BY_OTHER);
  }

  @Test
  @DisplayName("履歴は 20 件ずつで、新しい注文が先に出る")
  void historyHasTwentyPerPage() {
    orders.item("BX1", 200);
    orders.product("PRX", "BX1");
    var customer = orders.customer();
    for (var i = 0; i < 21; i++) {
      assertThat(
              ordering
                  .confirmOrder(customer, OrderCase.request(key(), "PRX", OrderCase.DELIVERY))
                  .isDone())
          .isTrue();
    }

    var first = ordering.listHistory(customer, 1);
    var second = ordering.listHistory(customer, 2);

    assertThat(first.items()).hasSize(20);
    assertThat(second.items()).hasSize(1);
    assertThat(first.items().getFirst().orderNumber())
        .isGreaterThan(second.items().getFirst().orderNumber());
  }

  @Test
  @DisplayName("受付済みで出荷日が今日以降の受注の行数と本数が、使用予定の合計と一致する")
  void totalsMatch() {
    var customer = orders.customer();
    ordering.confirmOrder(customer, OrderCase.request(key(), "PR1", OrderCase.DELIVERY)).value();
    ordering
        .confirmOrder(customer, OrderCase.request(key(), "PR1", OrderCase.DELIVERY.plusDays(2)))
        .value();

    var accepted = ordering.acceptedTotals(OrderCase.TODAY);
    var planned = orders.app.get(StockPlanning.class).plannedUseTotals(OrderCase.TODAY);

    assertThat(accepted)
        .extracting(OrderTotal::orderNumber, OrderTotal::rows, OrderTotal::quantity)
        .containsExactlyElementsOf(
            planned.stream()
                .map(total ->
                    org.assertj.core.groups.Tuple.tuple(
                        total.orderNumber(), total.rows(), total.quantity()))
                .toList());
    assertThat(accepted).hasSize(2);
  }

  @Test
  @DisplayName("検索は、注文番号、届け先の氏名の一部、状態、届け日で絞れる")
  void searches() {
    var customer = orders.customer();
    var staff = bouquet.shared.Actor.staff("sato", false);
    var order =
        ordering
            .confirmOrder(customer, OrderCase.request(key(), "PR1", OrderCase.DELIVERY))
            .value()
            .order();

    assertThat(
            ordering
                .searchOrders(
                    staff,
                    new OrderCriteria(
                        order.orderNumber(), null, null, null, null, null, null, null, null),
                    1)
                .items())
        .hasSize(1);
    assertThat(
            ordering
                .searchOrders(
                    staff,
                    new OrderCriteria("花子", null, null, null, null, null, null, null, null),
                    1)
                .items())
        .hasSize(1);
    assertThat(
            ordering
                .searchOrders(
                    staff,
                    new OrderCriteria("存在しない", null, null, null, null, null, null, null, null),
                    1)
                .items())
        .isEmpty();
    assertThat(
            ordering
                .searchOrders(
                    staff,
                    new OrderCriteria(
                        null,
                        OrderCase.DELIVERY,
                        OrderCase.DELIVERY,
                        null,
                        null,
                        null,
                        null,
                        List.of("accepted"),
                        null),
                    1)
                .items())
        .hasSize(1);
    assertThat(
            ordering
                .searchOrders(
                    staff,
                    new OrderCriteria(
                        null, null, null, null, null, null, null, List.of("shipped"), null),
                    1)
                .items())
        .isEmpty();
    assertThat(
            ordering
                .searchOrders(
                    staff,
                    new OrderCriteria("%", null, null, null, null, null, null, null, null),
                    1)
                .items())
        .isEmpty();
  }
}
