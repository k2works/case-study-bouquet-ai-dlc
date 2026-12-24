package bouquet.web;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.ModelAndView;

/** 失敗の画面の入口。頼まれた場所から入口（社内か得意先）を決め、その入口の枠で画面を作る。保存場所は使わない。 */
@Controller
public class FailureScreens implements ErrorController {
  private final List<Area> areas;

  FailureScreens(List<Area> areas) {
    this.areas = areas;
  }

  @RequestMapping("${spring.web.error.path:${error.path:/error}}")
  ModelAndView show(HttpServletRequest request) {
    var status = (Integer) request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
    var location = RequestFacts.locationOf(request);
    var query = location.indexOf('?');
    var path = query < 0 ? location : location.substring(0, query);
    var area =
        areas.stream()
            .filter(candidate -> candidate.covers(path))
            .findFirst()
            .orElse(areas.getFirst());
    return area.failureScreen(request, status == null ? 404 : status);
  }
}
