package bouquet.stockplanning;

import java.time.Instant;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/** 在庫の増減の記録（K5）。足すだけで、変えない。 */
record StockChange(
    String stockChangeId,
    String lotId,
    Kind kind,
    int quantity,
    int quantityBefore,
    int quantityAfter,
    LocalDate businessDate,
    @Nullable String staffId,
    Instant recordedAt) {

  /** 増減の種類。U1 が作るのはこの 2 つだけ。 */
  enum Kind {
    RECEIVED,
    INITIAL
  }
}
