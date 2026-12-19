package bouquet.stockplanning.calculation;

import java.time.LocalDate;

/**
 * 手元にある、または入荷する予定の、ひとまとまりの花。
 *
 * @param number 入荷分の番号か発注番号。入荷日と期限が同じときの順番に使う
 * @param expiryDate この日の使用まで使える
 */
public record Lot(String number, LocalDate arrivalDate, LocalDate expiryDate, int quantity) {}
