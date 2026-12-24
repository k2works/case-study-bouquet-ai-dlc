package com.bouquet.staffconsole;

import static com.bouquet.staffconsole.StaffMenu.PROJECTION;

import com.bouquet.projection.screen.ProjectionScreen;
import com.bouquet.shared.SessionToken;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/** 在庫推移（S-07）です。単品を 1 つ選んで、今日から 14 日分を見ます。読むだけで、保存も発注もしません（BR29.2、BR28.10）。 */
@Controller
class ProjectionController {

  private final StaffPages pages;
  private final ProjectionScreen projection;

  ProjectionController(StaffPages pages, ProjectionScreen projection) {
    this.pages = pages;
    this.projection = projection;
  }

  /**
   * 選んだ単品の在庫推移です。
   *
   * @param itemId 単品の番号。なければ、単品の一覧の先頭を出す
   */
  @GetMapping(PROJECTION)
  ModelAndView open(SessionToken token, @RequestParam(required = false) String itemId) {
    return pages.open(
        token,
        PROJECTION,
        opened ->
            pages.showOr(
                projection.open(token, itemId),
                opened,
                page -> pages.page("projection", PROJECTION, opened).addObject("page", page)));
  }
}
