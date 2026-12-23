package bouquet.stockplanning.calculation;

import java.time.LocalDate;

/** 廃棄の見込み。その日が期限の分の、残りの本数。 */
public record Wasted(LocalDate date, int quantity) {}
