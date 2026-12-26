package bouquet.stockplanning.calculation;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u7")
@DisplayName("入荷分の割り当て（BR40.2）")
class LotAllocatorTest {
  private static final LocalDate TODAY = LocalDate.parse("2026-04-10");

  private static AvailableLot lot(String id, String item, String arrival, String expiry, int n) {
    return new AvailableLot(id, item, LocalDate.parse(arrival), LocalDate.parse(expiry), n);
  }

  private static OrderNeed order(String number, ItemNeed... needs) {
    return new OrderNeed(number, List.of(needs));
  }

  @Test
  @DisplayName("入荷日の古い順に使い、複数の入荷分にまたがって分ける")
  void usesOldestFirstAndSplits() {
    var lots =
        List.of(
            lot("L2", "A", "2026-04-09", "2026-04-20", 10),
            lot("L1", "A", "2026-04-08", "2026-04-20", 3));

    var result = LotAllocator.allocate(TODAY, List.of(order("O1", new ItemNeed("A", 5))), lots);

    assertThat(result.of("O1").orElseThrow().pieces())
        .containsExactly(
            new LotPiece("L1", "A", LocalDate.parse("2026-04-08"), 3),
            new LotPiece("L2", "A", LocalDate.parse("2026-04-09"), 2));
    assertThat(result.skipped()).isEmpty();
  }

  @Test
  @DisplayName("足りない受注は何も使わずに飛ばし、不足を返す。次の受注には影響しない")
  void skipsShortOrderWithoutUsing() {
    var lots = List.of(lot("L1", "A", "2026-04-08", "2026-04-20", 6));

    var result =
        LotAllocator.allocate(
            TODAY,
            List.of(
                order("O1", new ItemNeed("A", 4)),
                order("O2", new ItemNeed("A", 4)),
                order("O3", new ItemNeed("A", 2))),
            lots);

    assertThat(result.allocated())
        .extracting(OrderAllocation::orderNumber)
        .containsExactly("O1", "O3");
    assertThat(result.shortfallOf("O2").orElseThrow().shortItems())
        .containsExactly(new ShortItem("A", 2));
    assertThat(result.of("O2")).isEmpty();
    assertThat(result.shortfallOf("O1")).isEmpty();
  }

  @Test
  @DisplayName("商品をまたいで、同じ単品の入荷分を注文番号の順に取り合う")
  void sharesLotsAcrossOrders() {
    var lots = List.of(lot("L1", "A", "2026-04-08", "2026-04-20", 5));

    var result =
        LotAllocator.allocate(
            TODAY,
            List.of(
                order("O1", new ItemNeed("A", 3)),
                order("O2", new ItemNeed("A", 3), new ItemNeed("B", 1))),
            lots);

    assertThat(result.of("O1")).isPresent();
    assertThat(result.shortfallOf("O2").orElseThrow().shortItems())
        .containsExactly(new ShortItem("A", 1), new ShortItem("B", 1));
  }

  @Test
  @DisplayName("期限の当日は使え、期限を過ぎた分、残り 0、まだ入荷していない分は使わない")
  void respectsExpiryAndArrival() {
    var lots =
        List.of(
            lot("TODAY", "A", "2026-04-01", "2026-04-10", 2),
            lot("EXPIRED", "A", "2026-04-01", "2026-04-09", 50),
            lot("EMPTY", "A", "2026-04-01", "2026-04-30", 0),
            lot("FUTURE", "A", "2026-04-11", "2026-04-30", 50));

    var result = LotAllocator.allocate(TODAY, List.of(order("O1", new ItemNeed("A", 3))), lots);

    assertThat(result.of("O1")).isEmpty();
    assertThat(result.shortfallOf("O1").orElseThrow().shortItems())
        .containsExactly(new ShortItem("A", 1));
    var fits = LotAllocator.allocate(TODAY, List.of(order("O1", new ItemNeed("A", 2))), lots);
    assertThat(fits.of("O1").orElseThrow().pieces())
        .containsExactly(new LotPiece("TODAY", "A", LocalDate.parse("2026-04-01"), 2));
  }

  @Test
  @DisplayName("同じ入力なら同じ結果で、入力を変えない")
  void isDeterministic() {
    var lots =
        List.of(
            lot("L2", "A", "2026-04-08", "2026-04-20", 4),
            lot("L1", "A", "2026-04-08", "2026-04-20", 4));
    var orders = List.of(order("O1", new ItemNeed("A", 6)));

    var first = LotAllocator.allocate(TODAY, orders, lots);
    var second = LotAllocator.allocate(TODAY, orders, lots);

    assertThat(first).isEqualTo(second);
    assertThat(first.of("O1").orElseThrow().pieces())
        .extracting(LotPiece::lotId, LotPiece::quantity)
        .containsExactly(
            org.assertj.core.groups.Tuple.tuple("L1", 4),
            org.assertj.core.groups.Tuple.tuple("L2", 2));
  }

  @Test
  @DisplayName("受注 100 件 × 材料 5 行でも、0.5 秒以内に終わる")
  void staysFastForTypicalDay() {
    var lots = new java.util.ArrayList<AvailableLot>();
    var orders = new java.util.ArrayList<OrderNeed>();
    for (var i = 0; i < 5; i++) {
      lots.add(lot("L" + i, "I" + i, "2026-04-01", "2026-05-01", 1000));
    }
    for (var n = 0; n < 100; n++) {
      var needs = new java.util.ArrayList<ItemNeed>();
      for (var i = 0; i < 5; i++) {
        needs.add(new ItemNeed("I" + i, 2));
      }
      orders.add(new OrderNeed("O%03d".formatted(n), needs));
    }
    var started = System.nanoTime();

    var result = LotAllocator.allocate(TODAY, orders, lots);

    assertThat(result.allocated()).hasSize(100);
    assertThat(System.nanoTime() - started).isLessThan(500_000_000L);
  }
}
