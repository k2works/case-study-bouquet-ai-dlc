package bouquet.ordering;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bouquet.shared.Actor;
import bouquet.shared.Result;
import bouquet.shared.database.Transactions;
import bouquet.stockplanning.StockPlanning;
import bouquet.stockplanning.calculation.ItemNeed;
import bouquet.stockplanning.calculation.LotPiece;
import bouquet.stockplanning.calculation.OrderNeed;
import bouquet.testing.TestDatabase;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u7")
@DisplayName("入荷分の割り当ての読み取りと、結束での消費（BR40.2、BR40.4、NFR7.31、NFR7.32、NFR7.39）")
class LotAllocationStoreTest {
  private static final Actor STAFF = Actor.staff("sato", false);

  private static OrderCase orders;
  private static StockPlanning planning;
  private static Transactions transactions;

  @BeforeAll
  static void start() {
    orders = new OrderCase(TestDatabase.migrated());
    planning = orders.app.get(StockPlanning.class);
    transactions = orders.app.get(Transactions.class);
  }

  @AfterAll
  static void stop() {
    orders.close();
  }

  @BeforeEach
  void prepare() {
    orders.clear();
    orders.item("BA001", 10);
  }

  private static OrderNeed need(String number, int quantity) {
    return new OrderNeed(number, List.of(new ItemNeed("BA001", quantity)));
  }

  private String fingerprint() {
    return orders
        .owner()
        .sql(
            "SELECT (SELECT coalesce(string_agg(lot_id || remaining_quantity || version, ','), '')"
                + " FROM stock_lot) || (SELECT count(*) FROM stock_change)")
        .query(String.class)
        .single();
  }

  // ---- 手順 8: 読み取り ----

  @Test
  @DisplayName("割り当ては読み取りだけで、何も変えない。同じ入力は同じ結果。足りない受注は不足つきで飛ばす")
  void planReadsOnly() {
    var before = fingerprint();
    var input = List.of(need("O000001", 6), need("O000002", 6), need("O000003", 3));

    var first = planning.planLotAllocation(input);
    var second = planning.planLotAllocation(input);

    assertThat(second).isEqualTo(first);
    assertThat(first.of("O000001")).isPresent();
    assertThat(first.shortfallOf("O000002")).isPresent();
    assertThat(first.shortfallOf("O000002").get().shortItems().getFirst().quantity()).isEqualTo(2);
    assertThat(first.of("O000003")).as("足りない受注の後でも、残りで足りる受注は通る").isPresent();
    assertThat(fingerprint()).isEqualTo(before);
  }

  @Test
  @DisplayName("期限を過ぎた入荷分と、到着日が今日より後の入荷分は使わない")
  void ignoresUnusableLots() {
    orders
        .owner()
        .sql(
            "INSERT INTO stock_lot (lot_id, item_code, arrival_date, expiry_date, received_quantity,"
                + " remaining_quantity, origin, purchase_number) VALUES"
                + " ('OLD', 'BA001', '2026-03-20', '2026-03-31', 50, 50, 'initial', NULL),"
                + " ('FUTURE', 'BA001', '2026-04-05', '2026-04-20', 50, 50, 'initial', NULL)")
        .update();

    var result = planning.planLotAllocation(List.of(need("O000001", 11)));

    assertThat(result.shortfallOf("O000001")).isPresent();
    assertThat(planning.planLotAllocation(List.of(need("O000001", 10))).of("O000001")).isPresent();
  }

  @Test
  @DisplayName("対象の単品がなければ、空の結果を返す")
  void emptyInput() {
    var result = planning.planLotAllocation(List.of());

    assertThat(result.allocated()).isEmpty();
    assertThat(result.skipped()).isEmpty();
  }

  // ---- 手順 9: 消費 ----

  @Test
  @DisplayName("取引の中で、残りを減らし、受注番号つきの bundled の行を足す。残りは入荷した本数 + 増減の合計と合う")
  void consumesInsideATransaction() {
    var piece = new LotPiece("L-BA001", "BA001", LocalDate.parse("2026-04-01"), 4);

    var result =
        transactions.runInOneTransaction(
            STAFF,
            () -> {
              planning.consumeLotsForBundling(STAFF, "O000001", List.of(piece));
              return Result.done(1);
            });

    assertThat(result.isDone()).isTrue();
    assertThat(orders.count("SELECT remaining_quantity FROM stock_lot WHERE lot_id = 'L-BA001'"))
        .isEqualTo(6);
    assertThat(
            orders.count(
                "SELECT -quantity FROM stock_change WHERE kind = 'bundled' AND order_number = 'O000001'"
                    + " AND quantity_before = 10 AND quantity_after = 6"))
        .isEqualTo(4);
    assertThat(
            orders.count(
                "SELECT count(*) FROM stock_lot l WHERE l.remaining_quantity <> l.received_quantity"
                    + " + coalesce((SELECT sum(c.quantity) FROM stock_change c WHERE c.lot_id = l.lot_id"
                    + " AND c.kind NOT IN ('received', 'initial')), 0)"))
        .as("不変条件")
        .isZero();
  }

  @Test
  @DisplayName("残りより多く消費する割り当ては断り、取引の中の変更も全部戻る")
  void refusesOverConsumption() {
    var before = fingerprint();
    var ok = new LotPiece("L-BA001", "BA001", LocalDate.parse("2026-04-01"), 4);
    var tooMany = new LotPiece("L-BA001", "BA001", LocalDate.parse("2026-04-01"), 7);

    assertThatThrownBy(() ->
            transactions.runInOneTransaction(
                STAFF,
                () -> {
                  planning.consumeLotsForBundling(STAFF, "O000001", List.of(ok));
                  planning.consumeLotsForBundling(STAFF, "O000002", List.of(tooMany));
                  return Result.done(1);
                }))
        .hasStackTraceContaining("入荷分の残りが足りません");
    assertThat(fingerprint()).isEqualTo(before);
  }

  @Test
  @DisplayName("本数が 1 未満の割り当てと、ない入荷分は断る")
  void refusesBadPieces() {
    var zero = new LotPiece("L-BA001", "BA001", LocalDate.parse("2026-04-01"), 0);
    var missing = new LotPiece("NONE", "BA001", LocalDate.parse("2026-04-01"), 1);

    assertThatThrownBy(() ->
            transactions.runInOneTransaction(
                STAFF,
                () -> {
                  planning.consumeLotsForBundling(STAFF, "O000001", List.of(zero));
                  return Result.done(1);
                }))
        .hasStackTraceContaining("入荷分の残りが足りません");
    assertThatThrownBy(() ->
            transactions.runInOneTransaction(
                STAFF,
                () -> {
                  planning.consumeLotsForBundling(STAFF, "O000001", List.of(missing));
                  return Result.done(1);
                }))
        .hasStackTraceContaining("入荷分がありません");
  }
}
