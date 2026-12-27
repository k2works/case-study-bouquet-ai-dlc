package bouquet.privacy;

import bouquet.ordering.UnshippedOrder;
import java.util.List;

/**
 * 消す操作の結果。画面に示す。保存しない。
 *
 * @param result 結果の種類
 * @param unshippedOrders 行わなかったとき、出荷前の受注の注文番号と状態。ほかは空
 * @param erasedOrderCount 消したとき、その得意先の受注の件数。ほかは 0
 */
public record ErasureOutcome(
    Kind result, List<UnshippedOrder> unshippedOrders, int erasedOrderCount) {
  /** 結果の種類。 */
  public enum Kind {
    /** 消した。 */
    COMPLETED,
    /** 行わなかった（出荷前の受注がある、または得意先を止められなかった）。 */
    DECLINED,
    /** すでに消してあった。 */
    ALREADY_ERASED,
    /** 同じ得意先の別の求めが進んでいる。 */
    IN_PROGRESS,
    /** 途中で止まった。求めは残り、得意先は終わるまでログインできない。 */
    INTERRUPTED
  }

  public ErasureOutcome {
    unshippedOrders = List.copyOf(unshippedOrders);
  }

  static ErasureOutcome of(Kind kind) {
    return new ErasureOutcome(kind, List.of(), 0);
  }
}
