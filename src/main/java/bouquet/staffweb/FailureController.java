package bouquet.staffweb;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.ModelAndView;

/** 失敗の画面。保存場所は使わない。 */
@Controller
class FailureController implements ErrorController {

  /** 送り直すフォームに残す、1 つの入力。 */
  public record Input(String name, String value) {}

  @RequestMapping("${spring.web.error.path:${error.path:/error}}")
  ModelAndView show(HttpServletRequest request) {
    var status = (Integer) request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
    var failure = failureOf(request, status);
    var location = RequestFacts.locationOf(request);
    var model = new HashMap<String, Object>();
    model.put("message", failure.message());
    model.put("requestNumber", RequestFacts.numberOf(request));
    model.put("location", location);
    model.put("canReload", failure == Failure.LOAD_FAILED);
    model.put("canResend", failure == Failure.SAVE_FAILED && !isSecret(location));
    model.put("inputs", failure == Failure.SAVE_FAILED ? inputsOf(request) : List.of());
    model.put("lostPhoto", failure == Failure.SAVE_FAILED && Uploads.hasFiles(request));
    model.put("list", listOf(failure));
    model.put("home", failure == Failure.SUSPENDED ? null : ReturnPath.HOME);
    return Pages.show("staff/failure", status == null ? 404 : status, model);
  }

  /** 見つからなかったものを、探し直せる一覧。なければ null。 */
  private static StaffWebRegistry.@Nullable Link listOf(Failure failure) {
    return switch (failure) {
      case ITEM_NOT_FOUND -> new StaffWebRegistry.Link("単品の一覧へ", "/basic-info/items");
      case PRODUCT_NOT_FOUND -> new StaffWebRegistry.Link("商品の一覧へ", "/basic-info/products");
      case SUPPLIER_NOT_FOUND -> new StaffWebRegistry.Link("仕入先の一覧へ", "/basic-info/suppliers");
      case STAFF_NOT_FOUND -> new StaffWebRegistry.Link("担当者の一覧へ", StaffGateFilter.STAFF_MEMBERS);
      default -> null;
    };
  }

  private static Failure failureOf(HttpServletRequest request, Integer status) {
    var sent = Failure.sentIn(request);
    if (sent != null) {
      return sent;
    }
    // この入口を直接開いたときと、仕組みの部品が番号だけを返したとき。
    if (status != null && status == 400) {
      return Failure.UNREADABLE;
    }
    return status == null || status < 500 ? Failure.NOT_FOUND : Failure.ofSystem(request);
  }

  /** パスワードを送る画面では、入力を残さない。 */
  private static boolean isSecret(String location) {
    return location.startsWith(StaffGateFilter.PASSWORD);
  }

  private static List<Input> inputsOf(HttpServletRequest request) {
    var inputs = new ArrayList<Input>();
    request
        .getParameterMap()
        .forEach((name, values) -> {
          var isHidden = name.equals("_csrf") || name.toLowerCase(Locale.ROOT).contains("password");
          if (!isHidden) {
            List.of(values).forEach(value -> inputs.add(new Input(name, value)));
          }
        });
    return inputs;
  }
}
