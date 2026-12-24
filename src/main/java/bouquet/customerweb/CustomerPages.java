package bouquet.customerweb;

import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.view.RedirectView;

/** 画面の答えの作り方。 */
final class CustomerPages {
  private CustomerPages() {}

  /** 変更の後に、見る画面へ進める（303）。読み直しても、同じ変更を送らない。 */
  static ModelAndView redirect(String path) {
    var view = new RedirectView(path);
    view.setStatusCode(HttpStatus.SEE_OTHER);
    view.setExposeModelAttributes(false);
    view.setExpandUriTemplateVariables(false);
    return new ModelAndView(view);
  }

  static ModelAndView show(String template, Map<String, ?> model) {
    return new ModelAndView(template, model);
  }

  static ModelAndView show(String template, int status, Map<String, ?> model) {
    return new ModelAndView(template, model, HttpStatus.valueOf(status));
  }
}
