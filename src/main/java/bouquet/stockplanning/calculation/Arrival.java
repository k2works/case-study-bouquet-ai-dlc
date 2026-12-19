package bouquet.stockplanning.calculation;

import java.time.LocalDate;

/** 入荷予定。 */
public record Arrival(String number, LocalDate date, int quantity) {}
