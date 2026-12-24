package bouquet.stockplanning;

import bouquet.stockplanning.calculation.ShipJudgement.Judgement;
import java.time.LocalDate;

/** 出荷日ごとの判定（K7 の judgeShipDates）。 */
public record DatedJudgement(LocalDate shipDate, Judgement judgement) {}
