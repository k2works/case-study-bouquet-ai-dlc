package bouquet.privacy;

import bouquet.ordering.UnshippedOrder;
import java.util.List;

/**
 * S9 の「個人情報を消す」の小窓の中身。読み取りだけで、何も変えない。確定の判断には使わない（確定は実行の中で確かめ直す）。
 *
 * @param orderCount 個人情報を消す対象の、過去の受注の件数（状態を問わない）
 * @param unshippedOrders 出荷前（受付済みと結束済み）の受注。1 件でもあれば、小窓は実行を出さない
 * @param inProgress 終わっていない求めがあるか
 * @param alreadyErased すでに消してあるか
 */
public record ErasurePreview(
    String customerId,
    int orderCount,
    List<UnshippedOrder> unshippedOrders,
    InProgress inProgress,
    boolean alreadyErased) {
  /** 終わっていない求めの状態。 */
  public enum InProgress {
    NONE,
    CHECKING,
    EXECUTING
  }

  public ErasurePreview {
    unshippedOrders = List.copyOf(unshippedOrders);
  }
}
