package bouquet.ordering.calculation;

import java.util.List;

/** 商品ごとの、作る数と、単品ごとの本数の合計。 */
public record ProductInstruction(
    String productCode, String productName, int makeCount, List<InstructionLine> itemTotals) {}
