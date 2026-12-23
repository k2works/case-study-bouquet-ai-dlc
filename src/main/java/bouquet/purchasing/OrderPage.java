package bouquet.purchasing;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 発注の一覧の 1 画面分（BR23.2）。
 *
 * @param nextAfter 次の画面を読むための、この画面の最後の発注番号。次の画面がなければ、ない
 */
public record OrderPage(List<PurchaseOrder> rows, @Nullable String nextAfter) {
  public static final int SIZE = 50;
}
