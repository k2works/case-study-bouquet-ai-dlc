package com.example.bouquet.inventoryprojection.domain;

import java.time.LocalDate;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.function.ToLongFunction;

/**
 * 数えた在庫。見込みの計算の始まりになる。
 *
 * @param quantity 入荷分の本数の合計
 * @param countedOn 在庫を入力した日
 */
public record CountedStock(long quantity, LocalDate countedOn) {

  /** 在庫を入力した日から 1 日ずつ出庫予定を引き、最初の日から決めた日数の見込みを返す（BR7.1）。 */
  public SortedMap<LocalDate, Forecast> forecast(
      LocalDate firstDate, int days, ToLongFunction<LocalDate> demandOn) {
    SortedMap<LocalDate, Forecast> forecasts = new TreeMap<>();
    Forecast forecast = new Forecast(quantity, 0);
    LocalDate start = countedOn.isBefore(firstDate) ? countedOn : firstDate;
    for (LocalDate date : start.datesUntil(firstDate.plusDays(days)).toList()) {
      // PC の時計を戻したときは、入力した日が先の日になることがある。その日までは引かない
      if (!date.isBefore(countedOn)) {
        forecast = forecast.after(demandOn.applyAsLong(date));
      }
      forecasts.put(date, forecast);
    }
    return forecasts.tailMap(firstDate);
  }
}
