package com.example.bouquet.staffui;

import org.springframework.http.HttpStatus;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.view.RedirectView;

/** 操作が終わったあとに、別の画面へ移す。開き直しても、同じ操作を送り直さない。 */
final class SeeOther {

  private SeeOther() {}

  static ModelAndView to(String address) {
    RedirectView view = new RedirectView(address);
    view.setStatusCode(HttpStatus.SEE_OTHER);
    view.setExposeModelAttributes(false);
    return new ModelAndView(view);
  }
}
