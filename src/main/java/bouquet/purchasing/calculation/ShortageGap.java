package bouquet.purchasing.calculation;

import java.time.LocalDate;

/** 不足の 1 日分。日付と本数だけ（個人の情報を含まない）。 */
public record ShortageGap(LocalDate date, int quantity) {}
