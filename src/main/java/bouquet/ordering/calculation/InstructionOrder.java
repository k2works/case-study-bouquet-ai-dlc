package bouquet.ordering.calculation;

import java.util.List;

/** 結束指示の入力。受付済みの受注 1 件の、商品と写した構成。 */
public record InstructionOrder(
    String orderNumber, String productCode, String productName, List<InstructionLine> lines) {}
