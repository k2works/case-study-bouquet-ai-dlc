package bouquet.purchasing.calculation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u4")
@DisplayName("発注する本数の切り上げと確かめ（BR21.1 から BR21.3、BR21.9）")
class OrderQuantitiesTest {

  @Test
  @DisplayName("必要な本数以上でいちばん小さい、購入単位数の倍数に切り上げる")
  void roundsUpToMultipleOfPurchaseUnit() {
    assertThat(OrderQuantities.minimumOrder(50, 100)).isEqualTo(100);
    assertThat(OrderQuantities.minimumOrder(100, 100)).isEqualTo(100);
    assertThat(OrderQuantities.minimumOrder(101, 100)).isEqualTo(200);
    assertThat(OrderQuantities.minimumOrder(120, 100)).isEqualTo(200);
    assertThat(OrderQuantities.minimumOrder(1, 1)).isEqualTo(1);
  }

  @Test
  @DisplayName("上限を超えない、必要な本数の最大は、購入単位数の倍数で 100000 以下のもの")
  void findsMaximumRequired() {
    assertThat(OrderQuantities.maximumRequired(300)).isEqualTo(99_900);
    assertThat(OrderQuantities.maximumRequired(100)).isEqualTo(100_000);
    assertThat(OrderQuantities.maximumRequired(1)).isEqualTo(100_000);
    assertThat(OrderQuantities.maximumRequired(10_000)).isEqualTo(100_000);
    assertThat(OrderQuantities.maximumRequired(100_001)).isZero();
  }

  @Test
  @DisplayName("本数 0 は断り、1 は通す。上限 100000 は通し、100001 は断る")
  void checksRequiredQuantityAtBoundaries() {
    assertThat(fields(OrderQuantities.check(0, null, 1))).containsExactly("requiredQuantity");
    assertThat(fields(OrderQuantities.check(null, null, 1))).containsExactly("requiredQuantity");
    assertThat(OrderQuantities.check(1, null, 1)).isEmpty();
    assertThat(OrderQuantities.check(100_000, null, 1)).isEmpty();
    var over = OrderQuantities.check(100_001, null, 1);
    assertThat(fields(over)).containsExactly("requiredQuantity");
    assertThat(over.getFirst().message()).contains("100000 本まで");
  }

  @Test
  @DisplayName("切り上げた本数が上限を超えるときは、入れられる最大の必要な本数を示して断る")
  void showsMaximumWhenRoundingUpExceedsLimit() {
    var problems = OrderQuantities.check(99_901, null, 300);

    assertThat(fields(problems)).containsExactly("requiredQuantity");
    assertThat(problems.getFirst().message()).isEqualTo("必要な本数は 99900 本までです（購入単位数 300）。");
    assertThat(OrderQuantities.check(99_900, null, 300)).isEmpty();
  }

  @Test
  @DisplayName("より多い倍数は通し、倍数でない本数と最小より少ない本数は断る")
  void checksOrderedQuantity() {
    assertThat(OrderQuantities.check(120, 300, 100)).isEmpty();
    var notMultiple = OrderQuantities.check(120, 250, 100);
    assertThat(fields(notMultiple)).containsExactly("orderedQuantity");
    assertThat(notMultiple.getFirst().message()).isEqualTo("発注する本数は 100 の倍数にしてください。");
    var tooFew = OrderQuantities.check(120, 100, 100);
    assertThat(fields(tooFew)).containsExactly("orderedQuantity");
    assertThat(tooFew.getFirst().message()).isEqualTo("必要な本数に足りません。最小は 200 本です。");
  }

  @Test
  @DisplayName("人が変えた発注する本数が 100000 を超えても断る。ちょうど 100000 は通す")
  void checksOrderedUpperLimit() {
    assertThat(OrderQuantities.check(99_950, 100_000, 100)).isEmpty();
    var over = OrderQuantities.check(99_950, 100_100, 100);
    assertThat(fields(over)).containsExactly("orderedQuantity");
    assertThat(over.getFirst().message()).contains("100000 本まで");
  }

  @Test
  @DisplayName("発注する本数が空なら、最小の本数として確かめる")
  void treatsMissingOrderedAsMinimum() {
    assertThat(OrderQuantities.orderedOrMinimum(null, 120, 100)).isEqualTo(200);
    assertThat(OrderQuantities.orderedOrMinimum(300, 120, 100)).isEqualTo(300);
  }

  static List<String> fields(List<Problem> problems) {
    return problems.stream().map(Problem::field).toList();
  }
}
