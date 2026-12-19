package com.example.bouquet.gateway;

import com.example.bouquet.staffui.StaffAddresses;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.RequestMapping;

/** 誤りの画面。得意先の画面で失敗したときは、得意先用の画面を示す。 */
@Controller
class ErrorScreenController implements ErrorController {

  /** アプリの中から移るアドレス。外から直接開いたときは、中身のない画面だけを示す。 */
  static final String ADDRESS = "/error";

  @RequestMapping(ADDRESS)
  String showError(HttpServletRequest request, HttpServletResponse response, Model model) {
    HttpStatus status = status(request);
    response.setStatus(status.value());
    model.addAttribute("message", message(status));
    if (status.is5xxServerError()) {
      model.addAttribute("inquiryNumber", request.getAttribute(EntryFilter.OPERATION_ID));
    }
    return isStaffScreen(request) ? "gateway/staff-error" : "gateway/storefront-error";
  }

  private static HttpStatus status(HttpServletRequest request) {
    Object code = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
    HttpStatus status = code instanceof Integer value ? HttpStatus.resolve(value) : null;
    return status == null ? HttpStatus.NOT_FOUND : status;
  }

  private static String message(HttpStatus status) {
    return switch (status) {
      case FORBIDDEN -> "画面を開き直して、もう一度お試しください";
      case CONTENT_TOO_LARGE -> "送る内容が多すぎます。内容を減らして、もう一度お試しください";
      case NOT_FOUND -> "画面が見つかりません。アドレスを確かめてください";
      default ->
          status.is5xxServerError() ? "うまくいきませんでした。もう一度お試しください" : "受け付けられませんでした。画面を開き直してください";
    };
  }

  private static boolean isStaffScreen(HttpServletRequest request) {
    Object address = request.getAttribute(RequestDispatcher.ERROR_REQUEST_URI);
    return address instanceof String text && text.startsWith(StaffAddresses.PREFIX);
  }
}
