package bouquet.stockplanning;

import java.time.LocalDate;

/** 単品の、ある出荷日の使用予定の合計。 */
record DailyUse(String itemCode, LocalDate shipDate, int quantity) {}
