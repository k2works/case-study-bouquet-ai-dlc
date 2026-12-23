package bouquet.staffweb;

import bouquet.shared.BusinessCalendar;
import bouquet.shared.InputNormalizer;
import bouquet.shared.JapaneseText;
import bouquet.stockplanning.ItemForecast;
import bouquet.stockplanning.StockPlanning;
import bouquet.stockplanning.calculation.DayForecast;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/** 在庫予定の一覧（S3、US3.1）。全部の単品の日別の見込みを、1 画面に示す。 */
@Controller
class ForecastListController {
  static final String PATH = "/forecast";
  static final String DAYS_MESSAGE = "日数は 1 から 90 の間で選んでください。";
  private static final int FIRST_DAYS = 14;
  private static final int MAX_DAYS = 90;
  private static final List<Integer> CHOICES = List.of(14, 30, 90);

  private final StockPlanning stockPlanning;
  private final BusinessCalendar calendar;

  ForecastListController(StockPlanning stockPlanning, BusinessCalendar calendar) {
    this.stockPlanning = stockPlanning;
    this.calendar = calendar;
  }

  /** 1 日の欄。 */
  public record Cell(LocalDate date, String shortDate, int remaining, int wasted, int shortage) {
    public boolean isMarked() {
      return wasted > 0 || shortage > 0;
    }
  }

  /** 1 つの単品の行。 */
  public record Row(
      String itemCode,
      String name,
      boolean isActive,
      int shortageDays,
      int shortageTotal,
      int wastedTotal,
      List<Cell> cells) {}

  @Screen
  @GetMapping(PATH)
  ModelAndView show(@RequestParam(defaultValue = "") String days) {
    var number = days.isEmpty() ? Integer.valueOf(FIRST_DAYS) : InputNormalizer.integer(days);
    var model = new HashMap<String, Object>();
    model.put("choices", CHOICES);
    model.put("days", number == null ? FIRST_DAYS : number);
    if (number == null || number < 1 || number > MAX_DAYS) {
      model.put("errors", FormErrors.of("days", DAYS_MESSAGE));
      model.put("rows", List.of());
      return Pages.show("staff/forecast-list", 422, model);
    }
    var forecasts = stockPlanning.getForecast(null, calendar.today(), number).value();
    model.put("errors", FormErrors.NONE);
    model.put("rows", forecasts.stream().map(ForecastListController::rowOf).toList());
    return Pages.show("staff/forecast-list", model);
  }

  private static Row rowOf(ItemForecast forecast) {
    var cells =
        forecast.days().stream()
            .map(day ->
                new Cell(
                    day.date(),
                    JapaneseText.shortDate(day.date()),
                    day.lots().stream().mapToInt(DayForecast.Remaining::remaining).sum(),
                    day.wasted(),
                    day.shortage()))
            .toList();
    var item = forecast.item();
    return new Row(
        item.itemCode(),
        item.name(),
        item.isActive(),
        (int) cells.stream().filter(cell -> cell.shortage() > 0).count(),
        cells.stream().mapToInt(Cell::shortage).sum(),
        cells.stream().mapToInt(Cell::wasted).sum(),
        cells);
  }
}
