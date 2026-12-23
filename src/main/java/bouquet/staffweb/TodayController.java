package bouquet.staffweb;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.servlet.ModelAndView;

/** 今日の作業（S2、US3.4）。知らせは、種類ごとに別々に読む。 */
@Controller
class TodayController {
  static final String PATH = "/today";
  static final String SCREEN = "S2";

  private final TodayWork work;
  private final StaffWebRegistry registry;

  TodayController(TodayWork work, StaffWebRegistry registry) {
    this.work = work;
    this.registry = registry;
  }

  @Screen
  @GetMapping(PATH)
  ModelAndView show() {
    var today = work.readAll();
    var model = new HashMap<String, Object>();
    model.put("sections", today.sections());
    model.put("counts", today.counts());
    model.put("hasFailure", today.sections().stream().anyMatch(TodayWork.Section::failed));
    model.put("noticeActions", actionsOf(today.sections()));
    return Pages.show("staff/today", model);
  }

  /** 知らせの行に、ほかの単位が足したリンク（K11、スロット「不足の行」）を付ける。 */
  private IdentityHashMap<TodayWork.TodoNotice, List<StaffWebRegistry.Link>> actionsOf(
      List<TodayWork.Section> sections) {
    var actions = new IdentityHashMap<TodayWork.TodoNotice, List<StaffWebRegistry.Link>>();
    for (var section : sections) {
      for (var notice : section.notices()) {
        if (!notice.context().isEmpty()) {
          actions.put(notice, registry.actionsOf(SCREEN, "不足の行", notice.context()));
        }
      }
    }
    return actions;
  }
}
