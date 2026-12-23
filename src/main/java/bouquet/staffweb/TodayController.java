package bouquet.staffweb;

import java.util.Map;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.servlet.ModelAndView;

/** 今日の作業（S2、US3.4）。知らせは、種類ごとに別々に読む。 */
@Controller
class TodayController {
  static final String PATH = "/today";

  private final TodayWork work;

  TodayController(TodayWork work) {
    this.work = work;
  }

  @Screen
  @GetMapping(PATH)
  ModelAndView show() {
    var today = work.readAll();
    return Pages.show(
        "staff/today",
        Map.of(
            "sections", today.sections(),
            "counts", today.counts(),
            "hasFailure", today.sections().stream().anyMatch(TodayWork.Section::failed)));
  }
}
