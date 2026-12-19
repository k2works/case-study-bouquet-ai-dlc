package bouquet.stockplanning.calculation;

import java.time.LocalDate;

/** 使用予定。 */
public record Use(LocalDate date, int quantity) {}
