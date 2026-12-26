package bouquet.stockplanning.calculation;

import java.util.List;

/** 割り当ての結果。足りた受注と、使う入荷分。 */
public record OrderAllocation(String orderNumber, List<LotPiece> pieces) {}
