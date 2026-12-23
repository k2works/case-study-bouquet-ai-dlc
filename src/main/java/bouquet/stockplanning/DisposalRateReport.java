package bouquet.stockplanning;

import java.time.LocalDate;
import java.util.List;

/** 廃棄率の集計（K5 の getDisposalRates）。保存せず、読むたびに決める。 */
public record DisposalRateReport(
    LocalDate from, LocalDate to, RateRow total, List<RateRow> items) {}
