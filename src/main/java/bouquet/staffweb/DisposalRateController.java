package bouquet.staffweb;

import bouquet.shared.BusinessCalendar;
import bouquet.shared.InputNormalizer;
import bouquet.stockplanning.StockPlanning;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/** 廃棄率の集計（S3-4、US8.2）。初めは、今日までの 30 日間を示す。 */
@Controller
class DisposalRateController {
  static final String PATH = "/disposal-rates";
  private static final int FIRST_PERIOD_DAYS = 30;
  private static final String DATE_MESSAGE = "日付は 2026-04-01 のような形で入れてください。";

  private final StockPlanning planning;
  private final BusinessCalendar calendar;

  DisposalRateController(StockPlanning planning, BusinessCalendar calendar) {
    this.planning = planning;
    this.calendar = calendar;
  }

  @Screen
  @GetMapping(PATH)
  ModelAndView show(
      @RequestParam(defaultValue = "") String from, @RequestParam(defaultValue = "") String to) {
    var today = calendar.today();
    var first = from.isEmpty() ? today.minusDays(FIRST_PERIOD_DAYS - 1L) : dateOf(from);
    var last = to.isEmpty() ? today : dateOf(to);
    var errors = new java.util.ArrayList<bouquet.shared.FieldError>();
    if (first == null) {
      errors.add(new bouquet.shared.FieldError("from", DATE_MESSAGE));
    }
    if (last == null) {
      errors.add(new bouquet.shared.FieldError("to", DATE_MESSAGE));
    }
    var model = new HashMap<String, Object>();
    model.put("from", first == null ? from : first.toString());
    model.put("to", last == null ? to : last.toString());
    model.put("rows", List.of());
    if (!errors.isEmpty()) {
      model.put("errors", new FormErrors(errors));
      return Pages.show("staff/disposal-rates", 422, model);
    }
    var result = planning.getDisposalRates(first, last);
    if (!result.isDone()) {
      model.put("errors", new FormErrors(result.refusal().fieldErrors()));
      return Pages.show("staff/disposal-rates", 422, model);
    }
    var report = result.value();
    model.put("errors", FormErrors.NONE);
    model.put("report", report);
    model.put("rows", report.items());
    return Pages.show("staff/disposal-rates", model);
  }

  private static @Nullable LocalDate dateOf(String text) {
    try {
      return LocalDate.parse(InputNormalizer.text(text));
    } catch (DateTimeParseException e) {
      return null;
    }
  }
}
