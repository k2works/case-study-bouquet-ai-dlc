package bouquet.stockplanning;

/** 試算の結果（K6 の simulate）。単品ごとに、変える前と後を並べる。 */
public record SimulationResult(String itemCode, Outcome before, Outcome after) {}
