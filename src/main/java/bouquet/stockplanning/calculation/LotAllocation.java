package bouquet.stockplanning.calculation;

import java.util.List;
import java.util.Optional;

/** 割り当ての全体。足りた受注は入力の順、飛ばした受注も入力の順。 */
public record LotAllocation(List<OrderAllocation> allocated, List<OrderShortfall> skipped) {

  /** 足りた受注の割り当て。 */
  public Optional<OrderAllocation> of(String orderNumber) {
    return allocated.stream().filter(one -> one.orderNumber().equals(orderNumber)).findFirst();
  }

  /** 飛ばした受注の不足。 */
  public Optional<OrderShortfall> shortfallOf(String orderNumber) {
    return skipped.stream().filter(one -> one.orderNumber().equals(orderNumber)).findFirst();
  }
}
