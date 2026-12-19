package com.bouquet.web;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.ModelAndView;

/** 画面の処理に届かなかった呼び出しや、その途中で失敗した呼び出しの画面を出します。 */
@Controller
class ErrorPageController implements ErrorController {

  /** 転送された結果の番号から、画面を選びます。直接開かれたときは、一般の失敗の画面を出します。 */
  @RequestMapping("/error")
  ModelAndView show(HttpServletRequest request) {
    Object status = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
    return switch (status) {
      case Integer code when code == 404 -> Pages.notFound();
      case Integer code when code == 403 -> Pages.expired();
      case Integer code when code < 500 -> Pages.unreadable(HttpStatusCode.valueOf(code));
      case null, default -> Pages.failure();
    };
  }
}
