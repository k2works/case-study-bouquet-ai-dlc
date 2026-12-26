package bouquet.stockplanning;

import java.time.Instant;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/**
 * 在庫の増減の記録（K5）。足すだけで、変えない。
 *
 * @param submissionKey 画面が持つ、送信ごとの 1 回限りの番号。印のない記録は空（NFR7.8）
 */
public record StockChange(
    String stockChangeId,
    String lotId,
    Kind kind,
    int quantity,
    int quantityBefore,
    int quantityAfter,
    LocalDate businessDate,
    @Nullable String staffId,
    Instant recordedAt,
    @Nullable String submissionKey) {

  /** 増減の種類。U1 は received と initial、U3 は disposed、damaged、miscounted を作る。 */
  public enum Kind {
    RECEIVED,
    INITIAL,
    /** 結束で使った分（U7）。受注番号は、増減の表の列に持つ。 */
    BUNDLED,
    DISPOSED,
    DAMAGED,
    MISCOUNTED
  }
}
