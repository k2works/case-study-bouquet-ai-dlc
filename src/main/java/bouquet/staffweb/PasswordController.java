package bouquet.staffweb;

import bouquet.accounts.Accounts;
import bouquet.accounts.StaffIdentity;
import bouquet.shared.Refusal;
import bouquet.shared.Secret;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.HashMap;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/** 新しいパスワードを決める（S1-2）。 */
@Controller
class PasswordController {
  private static final String NEW_PASSWORD = "newPassword";

  private final Accounts accounts;
  private final StaffCookies cookies;
  private final ReturnPath returnPath;

  PasswordController(Accounts accounts, StaffCookies cookies, ReturnPath returnPath) {
    this.accounts = accounts;
    this.cookies = cookies;
    this.returnPath = returnPath;
  }

  @GetMapping(StaffGateFilter.PASSWORD)
  ModelAndView open(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @RequestParam(required = false) @Nullable String next) {
    return identity.mustChangePassword()
        ? page(200, identity, next, FormErrors.NONE)
        : Pages.redirect(ReturnPath.HOME);
  }

  /** 決めた後のパスワードの変更は、U1 の画面からは行えない。 */
  @PostMapping(StaffGateFilter.PASSWORD)
  ModelAndView decide(
      @RequestAttribute(RequestFacts.IDENTITY) StaffIdentity identity,
      @RequestParam(defaultValue = "") String newPassword,
      @RequestParam(defaultValue = "") String newPasswordAgain,
      @RequestParam(required = false) @Nullable String next,
      HttpServletRequest request,
      HttpServletResponse response) {
    if (!identity.mustChangePassword()) {
      return Pages.redirect(ReturnPath.HOME);
    }
    if (!newPassword.equals(newPasswordAgain)) {
      RequestFacts.refuse(request, Refusal.INVALID_INPUT);
      return page(422, identity, next, FormErrors.of("newPasswordAgain", "2つの入力が違います。"));
    }
    var result = accounts.changePassword(identity.actor(), new Secret(newPassword));
    if (!result.isDone()) {
      var refusal = result.refusal();
      RequestFacts.refuse(request, refusal.reason());
      var errors =
          refusal.reason().equals(Accounts.INVALID_LENGTH)
              ? FormErrors.of(NEW_PASSWORD, "12文字以上 64文字までで入れてください。")
              : new FormErrors(refusal.fieldErrors());
      return page(422, identity, next, errors);
    }
    cookies.startSession(request, response, result.value());
    return Pages.redirect(returnPath.resolve(next));
  }

  private static ModelAndView page(
      int status, StaffIdentity identity, @Nullable String next, FormErrors errors) {
    var model = new HashMap<String, Object>();
    model.put("staffId", identity.actor().id());
    model.put("next", next);
    model.put("errors", errors);
    return Pages.show("staff/password", status, model);
  }
}
