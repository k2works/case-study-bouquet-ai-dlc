package bouquet.staffweb;

import bouquet.shared.BusinessCalendar;
import bouquet.shared.InputNormalizer;
import bouquet.shared.JapaneseText;
import bouquet.stockplanning.ItemCounts;
import bouquet.stockplanning.ItemForecast;
import bouquet.stockplanning.StockPlanning;
import java.time.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/** 単品の日別の表（S3-1、US3.2）。 */
@Controller
class ForecastController {
  private static final String SCREEN = "S3-1";
  private static final List<Integer> PERIODS = List.of(14, 30, 90);
  private static final int FIRST_PERIOD = 14;
  private static final ItemCounts NOTHING = new ItemCounts(0, 0, 0);

  private final StockPlanning stockPlanning;
  private final BusinessCalendar calendar;
  private final StaffWebRegistry registry;
  private final Clock clock;

  ForecastController(
      StockPlanning stockPlanning,
      BusinessCalendar calendar,
      StaffWebRegistry registry,
      Clock clock) {
    this.stockPlanning = stockPlanning;
    this.calendar = calendar;
    this.registry = registry;
    this.clock = clock;
  }

  @Screen
  @GetMapping("/items/{itemCode}/forecast")
  ModelAndView show(
      @PathVariable String itemCode,
      @RequestParam(defaultValue = "") String days,
      @RequestParam(defaultValue = "") String columns) {
    var period = periodOf(days);
    var showsAll = columns.equals("all");
    // 読み始める前の時刻を示す。示した時刻より古い内容が混ざらないようにするため。
    var readAt = clock.instant();
    var forecast =
        stockPlanning.getForecast(List.of(itemCode), calendar.today(), period).value().stream()
            .findFirst()
            .orElseThrow(() -> new FailureException(Failure.ITEM_NOT_FOUND));
    var table = ForecastTable.of(forecast, showsAll);

    var model = new HashMap<String, Object>();
    model.put("item", forecast.item());
    model.put("forecast", forecast);
    model.put("table", table);
    model.put("asOf", JapaneseText.dateTime(readAt) + " の内容です");
    model.put("periods", PERIODS);
    model.put("days", period);
    // 期間を変えても、読み直しても、列の見せ方を保つ。
    model.put("keepColumns", showsAll ? "&columns=all" : "");
    model.put("isEmpty", isEmpty(forecast, table));
    model.put("actions", registry.actionsOf(SCREEN, "見出しの下", Map.of("itemCode", itemCode)));
    model.put("rowActions", rowActions(itemCode, table));
    model.put("shortages", shortagesOf(itemCode, period));
    return Pages.show("staff/forecast", model);
  }

  /** 不足ごとの、発注の最終日と、間に合うか。間に合わなければ、影響を受ける受注（BR17.1、BR17.2）。 */
  private List<CorrectionController.ShortageLine> shortagesOf(String itemCode, int period) {
    return stockPlanning.listShortages(List.of(itemCode), calendar.today(), period).value().stream()
        .map(CorrectionController::lineOf)
        .toList();
  }

  /** 選べる期間のほかが指定されたら、初めの期間とする（BR5.8）。 */
  private static int periodOf(String days) {
    var number = InputNormalizer.integer(days);
    return number != null && PERIODS.contains(number) ? number : FIRST_PERIOD;
  }

  /** 示す期間より先の予定も確かめてから、何もないと伝える。 */
  private boolean isEmpty(ItemForecast forecast, ForecastTable table) {
    return table.isEmpty()
        && forecast.expiredUnrecorded() == 0
        && stockPlanning.getItemCounts(forecast.item().itemCode()).equals(NOTHING);
  }

  /** 不足のある日に、ほかの単位が足したリンク。日付の文字で引く。 */
  private Map<String, List<StaffWebRegistry.Link>> rowActions(
      String itemCode, ForecastTable table) {
    var links = new HashMap<String, List<StaffWebRegistry.Link>>();
    for (var row : table.rows()) {
      if (row.shortage() > 0) {
        var date = row.date().toString();
        links.put(
            date,
            registry.actionsOf(
                SCREEN,
                "不足の行",
                Map.of(
                    "itemCode",
                    itemCode,
                    "date",
                    date,
                    "quantity",
                    String.valueOf(row.shortage()))));
      }
    }
    return links;
  }
}
