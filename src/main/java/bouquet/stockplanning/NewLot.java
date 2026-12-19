package bouquet.stockplanning;

import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/** 足す入荷分（K5 の receiveLot の入力）。 */
public record NewLot(
    String itemCode,
    LocalDate arrivalDate,
    int quantity,
    StockLot.Origin origin,
    @Nullable String purchaseNumber) {}
