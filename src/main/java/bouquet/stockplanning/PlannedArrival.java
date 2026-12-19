package bouquet.stockplanning;

import java.time.LocalDate;

/** 入荷予定（K5）。まだ入荷していない発注ごとに 1 つ。 */
public record PlannedArrival(
    String purchaseNumber, String itemCode, LocalDate expectedArrivalDate, int quantity) {}
