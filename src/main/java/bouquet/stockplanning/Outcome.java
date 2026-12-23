package bouquet.stockplanning;

import bouquet.stockplanning.calculation.Shortage;
import bouquet.stockplanning.calculation.Wasted;
import java.util.List;

/** 試算の、変える前か後の、不足と廃棄の見込み。 */
public record Outcome(List<Shortage> shortages, List<Wasted> wasted) {}
