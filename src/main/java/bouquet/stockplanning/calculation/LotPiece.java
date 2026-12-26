package bouquet.stockplanning.calculation;

import java.time.LocalDate;

/** 割り当ての結果。1 つの入荷分（入荷日つき）から使う本数。 */
public record LotPiece(String lotId, String itemCode, LocalDate arrivalDate, int quantity) {}
