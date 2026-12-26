package bouquet.ordering;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.stockplanning.StockPlanning;
import bouquet.testing.TestDatabase;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u7")
@DisplayName("得意先の注文で生じた不足が、今日の作業の不足の一覧に加わる（AC3.4.3）")
class OrderShortageInTodayWorkTest {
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
    orders.item("BA001", 10);
    orders.item("BA002", 10);
    orders.product("PR1", "BA001", "BA002");
  }

  @Test
  @DisplayName("在庫がなくても発注が間に合う日の注文を受けると、その単品の不足が一覧に出る。注文の前は出ない")
  void orderCreatedShortageAppears() {
    var planning = orders.app.get(StockPlanning.class);
    var ordering = orders.app.get(Ordering.class);
    orders.owner().sql("UPDATE stock_lot SET remaining_quantity = 0").update();
    assertThat(planning.listShortages(null, OrderCase.TODAY, 14).value()).isEmpty();

    var result =
        ordering.confirmOrder(
            orders.customer(),
            OrderCase.request(UUID.randomUUID().toString(), "PR1", OrderCase.DELIVERY.plusDays(5)));
    assertThat(result.isDone()).isTrue();

    var shortages = planning.listShortages(null, OrderCase.TODAY, 14).value();
    assertThat(shortages)
        .extracting(shortage -> shortage.itemCode())
        .containsExactlyInAnyOrder("BA001", "BA002");
    assertThat(shortages).allSatisfy(shortage -> assertThat(shortage.quantity()).isEqualTo(1));
  }
}
