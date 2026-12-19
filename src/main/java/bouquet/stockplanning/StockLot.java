package bouquet.stockplanning;

import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/** 入荷分（K5）。期限は入荷したときに決め、後から変えない。 */
public record StockLot(
    String lotId,
    String itemCode,
    LocalDate arrivalDate,
    LocalDate expiryDate,
    int receivedQuantity,
    int remainingQuantity,
    Origin origin,
    @Nullable String purchaseNumber,
    int version) {

  /** 入荷分の出どころ。 */
  public enum Origin {
    /** 発注したもの。 */
    PURCHASE,
    /** 使い始めに登録したもの。 */
    INITIAL
  }
}
