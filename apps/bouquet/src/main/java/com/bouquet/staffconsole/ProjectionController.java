package com.bouquet.staffconsole;

import static com.bouquet.staffconsole.StaffMenu.PROJECTION;

import com.bouquet.projection.screen.ProjectionPage;
import com.bouquet.projection.screen.ProjectionPage.PageState;
import com.bouquet.projection.screen.ProjectionScreen;
import com.bouquet.projection.screen.ProjectionView.Day;
import com.bouquet.shared.EventLog;
import com.bouquet.shared.Result;
import com.bouquet.shared.SessionToken;
import com.bouquet.web.Pages;
import java.util.List;
import java.util.function.Function;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/** 在庫推移（S-07）です。単品を 1 つ選んで、今日から 14 日分を見ます。読むだけで、保存も発注もしません（BR29.2、BR28.10）。 */
@Controller
class ProjectionController {

  /** 読めなかったときの文章です。途中までの表は出しません（NFR8.56）。 */
  private static final String FAILURE_TEXT = "在庫推移を表示できませんでした。もう一度お試しください。";

  /** 想定外のエラーを記録するときの操作の名前です。U6 の入口と同じ名前にします（NFR8.71）。 */
  private static final String OPERATION = "projection.open";

  private final StaffPages pages;
  private final ProjectionScreen projection;
  private final Function<List<Day>, StockChart> chartMaker;

  @Autowired
  ProjectionController(StaffPages pages, ProjectionScreen projection) {
    this(pages, projection, StockChart::of);
  }

  /**
   * @param chartMaker 14 日分から、グラフ用の値を作る部分。テストで、失敗を起こすために差し替える
   */
  ProjectionController(
      StaffPages pages, ProjectionScreen projection, Function<List<Day>, StockChart> chartMaker) {
    this.pages = pages;
    this.projection = projection;
    this.chartMaker = chartMaker;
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
              page -> withChart(pages.page("projection", PROJECTION, opened), page));
        });
  }

  /**
   * 表と同じ結果から、グラフ用の値を足します。表を出す状態（NORMAL）のときだけです（BR39.2）。
   *
   * <p>作れなかったときは、グラフ用の値だけを足さず、表は出します。記録には、種類と起きた場所だけを残します（NFR8.71）。
   */
  private ModelAndView withChart(ModelAndView screen, ProjectionPage page) {
    screen.addObject("page", page);
    if (page.state() != PageState.NORMAL) {
      return screen;
    }
    try {
      screen.addObject("chart", chartMaker.apply(page.view().days()));
    } catch (RuntimeException failure) {
      EventLog.fault(OPERATION, failure);
    }
    return screen;
  }
}
