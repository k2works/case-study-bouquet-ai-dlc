package bouquet.staffweb;

import bouquet.shared.JapaneseText;
import bouquet.stockplanning.ItemForecast;
import bouquet.stockplanning.calculation.DayForecast;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * 日別の表の、見せ方（S3-1）。
 *
 * @param remainingHeadings 残りの列の見出し。古い順。品質維持が 0 日で残りがなければ空
 * @param isCollapsed 新しい分の列を、合計にまとめているか
 * @param canCollapse 列が多く、まとめられるか
 */
public record ForecastTable(
    List<String> remainingHeadings, boolean isCollapsed, boolean canCollapse, List<Row> rows) {
  private static final int MAX_COLUMNS = 7;
  private static final int COLUMNS_WHEN_COLLAPSED = 3;

  /** 1 日の行。 */
  public record Row(
      LocalDate date,
      String shortDate,
      int arrivals,
      int uses,
      List<Integer> remaining,
      int wasted,
      int shortage) {

    boolean isEmpty() {
      return arrivals == 0
          && uses == 0
          && wasted == 0
          && shortage == 0
          && remaining.stream().allMatch(quantity -> quantity == 0);
    }
  }

  static ForecastTable of(ItemForecast forecast, boolean showsAll) {
    var columns = countColumns(forecast);
    var canCollapse = columns > MAX_COLUMNS;
    var isCollapsed = canCollapse && !showsAll;
    var separate = isCollapsed ? COLUMNS_WHEN_COLLAPSED : columns;

    var headings = new ArrayList<String>();
    for (var age = columns - 1; age >= columns - separate; age--) {
      headings.add(age == 0 ? "当日の入荷" : age + "日前");
    }
    if (isCollapsed) {
      headings.add("それより新しい分の合計");
    }
    var rows =
        forecast.days().stream().map(day -> rowOf(day, columns, separate, isCollapsed)).toList();
    return new ForecastTable(List.copyOf(headings), isCollapsed, canCollapse, rows);
  }

  /** 日数を短くした後も、前に入荷した分が欠けない数。 */
  private static int countColumns(ItemForecast forecast) {
    var oldest =
        forecast.days().stream()
            .filter(day -> !day.lots().isEmpty())
            .mapToInt(day -> ageOn(day.date(), day.lots().getFirst()) + 1)
            .max()
            .orElse(0);
    return Math.max(forecast.item().shelfLifeDays(), oldest);
  }

  private static Row rowOf(DayForecast day, int columns, int separate, boolean isCollapsed) {
    var byAge = new int[columns];
    day.lots().forEach(lot -> byAge[ageOn(day.date(), lot)] = lot.remaining());
    var remaining = new ArrayList<Integer>();
    for (var age = columns - 1; age >= columns - separate; age--) {
      remaining.add(byAge[age]);
    }
    if (isCollapsed) {
      var newer = 0;
      for (var age = 0; age < columns - separate; age++) {
        newer = Math.addExact(newer, byAge[age]);
      }
      remaining.add(newer);
    }
    return new Row(
        day.date(),
        JapaneseText.shortDate(day.date()),
        day.arrivals(),
        day.uses(),
        List.copyOf(remaining),
        day.wasted(),
        day.shortage());
  }

  /** 入荷から何日たったか。当日なら 0。 */
  private static int ageOn(LocalDate date, DayForecast.Remaining lot) {
    return Math.toIntExact(ChronoUnit.DAYS.between(lot.arrivalDate(), date));
  }

  /** 示す期間に、在庫も予定もないか。 */
  boolean isEmpty() {
    return rows.stream().allMatch(Row::isEmpty);
  }
}
