package bouquet.customerweb;

import bouquet.web.RequestFacts;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import java.util.HashMap;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.ModelAndView;

/** 得意先の失敗の画面。保存場所は使わない。中身のエラーは示さず、問い合わせ番号だけを示す。入力は送り直しのために残さない（個人情報を画面に戻さない）。 */
@Component
class CustomerFailureController {

  ModelAndView show(HttpServletRequest request) {
    var status = (Integer) request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
    var failure = failureOf(request, status);
    var model = new HashMap<String, Object>();
    model.put("message", failure.message());
    model.put("requestNumber", RequestFacts.numberOf(request));
    model.put("canReload", failure == CustomerFailure.LOAD_FAILED);
    model.put("home", failure == CustomerFailure.SUSPENDED ? null : CustomerPaths.PRODUCTS);
    return CustomerPages.show("shop/failure", status == null ? 404 : status, model);
  }

  private static CustomerFailure failureOf(HttpServletRequest request, Integer status) {
    var sent = CustomerFailure.sentIn(request);
    if (sent != null) {
      return sent;
    }
    if (status != null && status == 400) {
      return CustomerFailure.UNREADABLE;
    }
    if (status == null || status < 500) {
      return CustomerFailure.NOT_FOUND;
    }
    return RequestFacts.isReading(request)
        ? CustomerFailure.LOAD_FAILED
        : CustomerFailure.SAVE_FAILED;
  }
}
