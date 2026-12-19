package bouquet.stockplanning.calculation;

import java.time.LocalDate;
import java.util.List;

/**
 * 1 日の在庫予定（K5 の getForecast の days）。
 *
 * @param lots その日の使用と廃棄の後の残り。入荷日の古い順
 * @param wasted その日が期限の分の残り
 * @param shortage その日の使用のうち、足りない本数。次の日に持ち越さない
 */
public record DayForecast(
    LocalDate date, int arrivals, int uses, List<Remaining> lots, int wasted, int shortage) {

  /** ある日に入荷した分の、残りの合計。 */
  public record Remaining(LocalDate arrivalDate, int remaining) {}
}
