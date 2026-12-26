package bouquet.stockplanning.calculation;

import java.time.LocalDate;

/** 割り当ての入力。入荷分の入荷日、期限、残りの本数。 */
public record AvailableLot(
    String lotId, String itemCode, LocalDate arrivalDate, LocalDate expiryDate, int remaining) {}
