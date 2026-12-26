package bouquet.ordering.calculation;

import java.time.YearMonth;

/** 月ごとの件数の 1 行。 */
public record MonthCount(YearMonth month, int count) {}
