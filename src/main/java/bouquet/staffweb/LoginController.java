package bouquet.staffweb;

import bouquet.accounts.Accounts;
import bouquet.accounts.LoginGrant;
import bouquet.shared.FieldErrors;
import bouquet.shared.InputNormalizer;
import bouquet.shared.Result;
import bouquet.shared.Secret;
import bouquet.web.SystemFailure;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.HashMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/** 社内ログイン（S1）とログアウト。 */
@Controller
class LoginController {
  private static final Map<String, String> MESSAGES =
      Map.of(
          Accounts.NOT_LOGGED_IN, "ログインしてください。",
          Accounts.SESSION_EXPIRED, "8時間操作がなかったため、ログインし直してください。記録していない入力は残っていません。",
          Accounts.TEMPORARY_EXPIRED, "仮のパスワードは、出してから 24時間を過ぎたため使えません。管理者に連絡してください。",
          Accounts.ACCOUNT_STOPPED, "この担当者IDは使えなくなりました。管理者に連絡してください。",
          Accounts.LOGIN_FAILED, "担当者IDかパスワードが違います。",
          Accounts.LOGIN_LOCKED, "15分間ログインできません。お急ぎのときは管理者に連絡してください。");

  private final Accounts accounts;
  private final StaffCookies cookies;
  private final ReturnPath returnPath;

  LoginController(Accounts accounts, StaffCookies cookies, ReturnPath returnPath) {
    this.accounts = accounts;
    this.cookies = cookies;
    this.returnPath = returnPath;
  }

  @GetMapping(StaffGateFilter.LOGIN)
  ModelAndView open(
      @RequestParam(required = false) @Nullable String reason,
      @RequestParam(required = false) @Nullable String next) {
    var message = reason == null ? null : MESSAGES.get(reason);
    return page(200, "", next, message, FormErrors.NONE);
  }

  @PostMapping(StaffGateFilter.LOGIN)
  ModelAndView logIn(
      @RequestParam(defaultValue = "") String staffId,
      @RequestParam(defaultValue = "") String password,
      @RequestParam(required = false) @Nullable String next,
      HttpServletRequest request,
      HttpServletResponse response) {
    var id = InputNormalizer.staffId(staffId);
    var errors = new FieldErrors();
    if (id.isEmpty()) {
      errors.add("staffId", "担当者IDを入れてください。");
    }
    if (password.isEmpty()) {
      errors.add("password", "パスワードを入れてください。");
    }
    if (!errors.isEmpty()) {
      var refusal = errors.toResult().refusal();
      RequestFacts.refuse(request, refusal.reason());
      return page(422, id, next, null, new FormErrors(refusal.fieldErrors()));
    }
    Result<LoginGrant> result;
    try {
      result = accounts.logIn(id, new Secret(password));
    } catch (RuntimeException e) {
      // 保存場所が使えなくても、担当者 ID を残してこの画面に戻す。
      RequestFacts.fail(request, e);
      var message = "ログインできませんでした。もう一度お試しください。問い合わせ番号: " + RequestFacts.numberOf(request);
      return page(SystemFailure.statusOf(e), id, next, message, FormErrors.NONE);
    }
    if (!result.isDone()) {
      var reason = result.refusal().reason();
      RequestFacts.refuse(request, reason);
      return page(401, id, next, MESSAGES.get(reason), FormErrors.NONE);
    }
    cookies.startSession(request, response, result.value().sessionToken());
    return Pages.redirect(
        result.value().mustChangePassword()
            ? returnPath.append(StaffGateFilter.PASSWORD, next)
            : returnPath.resolve(next));
  }

  @PostMapping(StaffGateFilter.LOGOUT)
  ModelAndView logOut(HttpServletRequest request, HttpServletResponse response) {
    cookies.readSession(request).ifPresent(accounts::logOut);
    cookies.endSession(request, response);
    return Pages.redirect(StaffGateFilter.LOGIN);
  }

  private static ModelAndView page(
      int status,
      String staffId,
      @Nullable String next,
      @Nullable String message,
      FormErrors errors) {
    var model = new HashMap<String, Object>();
    model.put("staffId", staffId);
    model.put("next", next);
    model.put("message", message);
    model.put("errors", errors);
    return Pages.show("staff/login", status, model);
  }
}
