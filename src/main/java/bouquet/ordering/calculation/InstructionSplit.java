package bouquet.ordering.calculation;

import java.util.List;

/** 足りる受注と、足りない受注。どちらも、渡された順を保つ。 */
public record InstructionSplit(
    List<InstructionOrder> sufficient, List<InstructionOrder> insufficient) {}
