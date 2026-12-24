package com.bouquet.staffconsole;

import static com.bouquet.staffconsole.StaffMenu.PROJECTION;

import com.bouquet.projection.screen.ProjectionPage;
import com.bouquet.projection.screen.ProjectionScreen;
import com.bouquet.shared.Result;
import com.bouquet.shared.SessionToken;
import com.bouquet.web.Pages;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/** 在庫推移（S-07）です。単品を 1 つ選んで、今日から 14 日分を見ます。読むだけで、保存も発注もしません（BR29.2、BR28.10）。 */
@Controller
class ProjectionController {

  /** 読めなかったときの文章です。途中までの表は出しません（NFR8.56）。 */
  private static final String FAILURE_TEXT = "在庫推移を表示できませんでした。もう一度お試しください。";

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
        opened -> {
          Result<ProjectionPage> result = projection.open(token, itemId);
          if (result instanceof Result.Failed<ProjectionPage>) {
            return Pages.failure(FAILURE_TEXT);
          }
          return pages.showOr(
              result,
              opened,
              page -> pages.page("projection", PROJECTION, opened).addObject("page", page));
        });
  }
}
