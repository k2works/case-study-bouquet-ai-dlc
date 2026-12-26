package bouquet.ordering.calculation;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u7")
@DisplayName("結束指示の組み立て（BR40.1、BR40.3）")
class BundlingInstructionRulesTest {
  private static final LocalDate TODAY = LocalDate.parse("2026-04-10");

  private static InstructionOrder order(String number, String product, InstructionLine... lines) {
    return new InstructionOrder(number, product, "花束 " + product, List.of(lines));
  }

  @Test
  @DisplayName("商品ごとに、作る数と、単品ごとの本数の合計を出す")
  void sumsByProduct() {
    var orders =
        List.of(
            order("O000001", "P2", new InstructionLine("B", 2)),
            order("O000002", "P1", new InstructionLine("A", 4), new InstructionLine("B", 1)),
            order("O000003", "P1", new InstructionLine("A", 4), new InstructionLine("B", 1)));

    var products = BundlingInstructionRules.byProduct(orders);

    assertThat(products).extracting(ProductInstruction::productCode).containsExactly("P1", "P2");
    assertThat(products.getFirst().makeCount()).isEqualTo(2);
    assertThat(products.getFirst().itemTotals())
        .containsExactly(new InstructionLine("A", 8), new InstructionLine("B", 2));
  }

  @Test
  @DisplayName("単品ごとの合計は、商品をまたいで足す")
  void sumsItemsAcrossProducts() {
    var orders =
        List.of(
            order("O000001", "P1", new InstructionLine("A", 4)),
            order("O000002", "P2", new InstructionLine("A", 1), new InstructionLine("C", 3)));

    assertThat(BundlingInstructionRules.itemTotals(orders))
        .containsExactly(new InstructionLine("A", 5), new InstructionLine("C", 3));
  }

  @Test
  @DisplayName("足りない受注を分け、足りる受注の順を保つ")
  void splitsSufficientOrders() {
    var orders =
        List.of(
            order("O000001", "P1", new InstructionLine("A", 1)),
            order("O000002", "P1", new InstructionLine("A", 1)),
            order("O000003", "P1", new InstructionLine("A", 1)));

    var split = BundlingInstructionRules.split(orders, Set.of("O000002"));

    assertThat(split.sufficient())
        .extracting(InstructionOrder::orderNumber)
        .containsExactly("O000001", "O000003");
    assertThat(split.insufficient())
        .extracting(InstructionOrder::orderNumber)
        .containsExactly("O000002");
  }

  @Test
  @DisplayName("対象がなければ空。商品も単品も出ない")
  void emptyWhenNoOrders() {
    assertThat(BundlingInstructionRules.byProduct(List.of())).isEmpty();
    assertThat(BundlingInstructionRules.itemTotals(List.of())).isEmpty();
  }

  @Test
  @DisplayName("出荷日を過ぎた受付済みを、案内の対象とする。当日と先の日は対象にしない")
  void findsOverdue() {
    assertThat(BundlingInstructionRules.isOverdue("accepted", TODAY, TODAY.minusDays(1))).isTrue();
    assertThat(BundlingInstructionRules.isOverdue("accepted", TODAY, TODAY)).isFalse();
    assertThat(BundlingInstructionRules.isOverdue("bundled", TODAY, TODAY.minusDays(1))).isTrue();
    assertThat(BundlingInstructionRules.isOverdue("shipped", TODAY, TODAY.minusDays(1))).isFalse();
  }

  @Test
  @DisplayName("区切りは、100 件ずつの表示の分け方だけ決める")
  void pagesBySections() {
    var numbers = java.util.stream.IntStream.range(0, 250).boxed().toList();

    var pages = BundlingInstructionRules.sections(numbers);

    assertThat(pages).hasSize(3);
    assertThat(pages.getFirst()).hasSize(100);
    assertThat(pages.getLast()).hasSize(50);
    assertThat(BundlingInstructionRules.sections(List.of())).isEmpty();
  }
}
