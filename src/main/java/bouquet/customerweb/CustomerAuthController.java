package bouquet.customerweb;

import bouquet.accounts.CustomerAccounts;
import bouquet.accounts.CustomerIdentity;
import bouquet.accounts.LoginGrant;
import bouquet.shared.FieldError;
import bouquet.shared.Result;
import bouquet.shared.Secret;
import bouquet.shared.database.BusyException;
import bouquet.web.RequestFacts;
import bouquet.web.SafeReturn;
import bouquet.web.SystemFailure;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.servlet.ModelAndView;

/** 得意先のログインと登録（C1）、新しいパスワード（C1-2）、ログアウト、残り時間。 */
@Controller
class CustomerAuthController {
  private static final Map<String, String> MESSAGES =
      Map.of(
          CustomerAccounts.NOT_LOGGED_IN, "ログインしてください。",
          CustomerAccounts.SESSION_EXPIRED, "60 分操作がなかったため、ログインし直してください。入力の途中の内容は残っています。",
          CustomerAccounts.TEMPORARY_EXPIRED, "仮のパスワードは、出してから 24 時間を過ぎたため使えません。お店にご連絡ください。",
          CustomerAccounts.ACCOUNT_STOPPED, "このアカウントは使えなくなりました。お店にご連絡ください。",
          CustomerAccounts.LOGIN_FAILED, "メールアドレスかパスワードが違います。",
          CustomerAccounts.LOGIN_LOCKED, "15 分間ログインできません。お急ぎのときは、お店にご連絡ください。");

  private final CustomerAccounts accounts;
  private final CustomerCookies cookies;
  private final SafeReturn safeReturn;
  private final ShopContactView contact;

  CustomerAuthController(
      CustomerAccounts accounts,
      CustomerCookies cookies,
      SafeReturn safeReturn,
      ShopContactView contact) {
    this.accounts = accounts;
    this.cookies = cookies;
    this.safeReturn = safeReturn;
    this.contact = contact;
  }

  // ---- ログイン ----

  @GetMapping(CustomerPaths.LOGIN)
  @CustomerScreen
  ModelAndView openLogin(
      @RequestParam(required = false) @Nullable String reason,
      @RequestParam(required = false) @Nullable String next) {
    return loginPage(200, "", next, reason == null ? null : MESSAGES.get(reason), Errors.NONE);
  }

  @PostMapping(CustomerPaths.LOGIN)
  ModelAndView logIn(
      @RequestParam(defaultValue = "") String email,
      @RequestParam(defaultValue = "") String password,
      @RequestParam(required = false) @Nullable String next,
      HttpServletRequest request,
      HttpServletResponse response) {
    var errors = new java.util.ArrayList<FieldError>();
    if (email.isBlank()) {
      errors.add(new FieldError("email", "メールアドレスを入れてください。"));
    }
    if (password.isEmpty()) {
      errors.add(new FieldError("password", "パスワードを入れてください。"));
    }
    if (!errors.isEmpty()) {
      RequestFacts.refuse(request, "invalid-input");
      return loginPage(422, email, next, null, new Errors(errors));
    }
    Result<LoginGrant> result;
    try {
      result = accounts.logIn(email, new Secret(password));
    } catch (BusyException e) {
      RequestFacts.refuse(request, "lock-timeout");
      return loginPage(503, email, next, busyMessage(), Errors.NONE);
    } catch (RuntimeException e) {
      RequestFacts.fail(request, e);
      return loginPage(
          SystemFailure.statusOf(e),
          email,
          next,
          "ログインできませんでした。もう一度お試しください。問い合わせ番号: " + RequestFacts.numberOf(request),
          Errors.NONE);
    }
    if (!result.isDone()) {
      var reason = result.refusal().reason();
      RequestFacts.refuse(request, reason);
      return loginPage(
          401,
          email,
          next,
          MESSAGES.get(reason),
          Errors.NONE,
          reason.equals(CustomerAccounts.LOGIN_LOCKED));
    }
    cookies.startSession(request, response, result.value().sessionToken());
    return CustomerPages.redirect(
        result.value().mustChangePassword()
            ? safeReturn.append(CustomerPaths.PASSWORD, next)
            : safeReturn.resolve(next, CustomerPaths.PRODUCTS));
  }

  // ---- 登録 ----

  @GetMapping(CustomerPaths.REGISTER)
  @CustomerScreen
  ModelAndView openRegister() {
    return registerPage(200, "", "", Errors.NONE, null);
  }

  @PostMapping(CustomerPaths.REGISTER)
  ModelAndView register(
      @RequestParam(defaultValue = "") String name,
      @RequestParam(defaultValue = "") String email,
      @RequestParam(defaultValue = "") String password,
      HttpServletRequest request,
      HttpServletResponse response) {
    Result<LoginGrant> result;
    try {
      result = accounts.register(name, email, new Secret(password));
    } catch (BusyException e) {
      RequestFacts.refuse(request, "lock-timeout");
      return registerPage(503, name, email, Errors.NONE, busyMessage());
    } catch (RuntimeException e) {
      RequestFacts.fail(request, e);
      return registerPage(
          SystemFailure.statusOf(e),
          name,
          email,
          Errors.NONE,
          "登録できませんでした。もう一度お試しください。問い合わせ番号: " + RequestFacts.numberOf(request));
    }
    if (!result.isDone()) {
      var refusal = result.refusal();
      RequestFacts.refuse(request, refusal.reason());
      if (refusal.reason().equals(CustomerAccounts.EMAIL_TAKEN)) {
        // 登録済みかどうかは示すが、新しい登録は作らない。ログインか店への連絡を案内する。
        return registerPage(
            409, name, email, Errors.NONE, "このメールアドレスは、すでに登録されています。ログインするか、お店にご連絡ください。");
      }
      return registerPage(422, name, email, new Errors(refusal.fieldErrors()), null);
    }
    cookies.startSession(request, response, result.value().sessionToken());
    return CustomerPages.redirect(CustomerPaths.PRODUCTS);
  }

  // ---- 新しいパスワード（C1-2） ----

  @GetMapping(CustomerPaths.PASSWORD)
  @CustomerScreen
  ModelAndView openPassword(@RequestParam(required = false) @Nullable String next) {
    return passwordPage(200, next, Errors.NONE, null);
  }

  @PostMapping(CustomerPaths.PASSWORD)
  ModelAndView decidePassword(
      @RequestParam(defaultValue = "") String newPassword,
      @RequestParam(defaultValue = "") String newPasswordAgain,
      @RequestParam(required = false) @Nullable String next,
      @RequestAttribute(CustomerGateFilter.IDENTITY) CustomerIdentity identity,
      HttpServletRequest request,
      HttpServletResponse response) {
    if (!newPassword.equals(newPasswordAgain)) {
      RequestFacts.refuse(request, "invalid-input");
      return passwordPage(
          422,
          next,
          new Errors(List.of(new FieldError("newPasswordAgain", "新しいパスワードと同じものを入れてください。"))),
          null);
    }
    Result<Secret> result;
    try {
      result = accounts.changePassword(identity.actor(), new Secret(newPassword));
    } catch (BusyException e) {
      RequestFacts.refuse(request, "lock-timeout");
      return passwordPage(503, next, Errors.NONE, busyMessage());
    } catch (RuntimeException e) {
      RequestFacts.fail(request, e);
      return passwordPage(
          SystemFailure.statusOf(e),
          next,
          Errors.NONE,
          "決められませんでした。もう一度お試しください。問い合わせ番号: " + RequestFacts.numberOf(request));
    }
    if (!result.isDone()) {
      RequestFacts.refuse(request, result.refusal().reason());
      return passwordPage(422, next, new Errors(result.refusal().fieldErrors()), null);
    }
    cookies.startSession(request, response, result.value());
    return CustomerPages.redirect(safeReturn.resolve(next, CustomerPaths.PRODUCTS));
  }

  // ---- ログアウトと残り時間 ----

  @PostMapping(CustomerPaths.LOGOUT)
  ModelAndView logOut(HttpServletRequest request, HttpServletResponse response) {
    cookies.readSession(request).ifPresent(accounts::logOut);
    cookies.endSession(request, response);
    return CustomerPages.redirect(CustomerPaths.LOGIN);
  }

  @GetMapping(path = CustomerPaths.REMAINING, produces = MediaType.TEXT_PLAIN_VALUE)
  @ResponseBody
  String remaining(@RequestAttribute(CustomerGateFilter.REMAINING_TIME) Duration remaining) {
    return String.valueOf(remaining.toSeconds());
  }

  /** 関門を通ったときに、期限が延びている。 */
  @PostMapping(CustomerPaths.EXTEND)
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void extend() {}

  // ---- 画面 ----

  private String busyMessage() {
    return "ただいま混み合っています。しばらくしてから、もう一度お試しください。";
  }

  private ModelAndView loginPage(
      int status, String email, @Nullable String next, @Nullable String message, Errors errors) {
    return loginPage(status, email, next, message, errors, false);
  }

  private ModelAndView loginPage(
      int status,
      String email,
      @Nullable String next,
      @Nullable String message,
      Errors errors,
      boolean showContact) {
    var model = new HashMap<String, Object>();
    model.put("email", email);
    model.put("next", next);
    model.put("message", message);
    model.put("errors", errors);
    model.put("contact", showContact ? contact.read() : null);
    return CustomerPages.show("shop/login", status, model);
  }

  private ModelAndView registerPage(
      int status, String name, String email, Errors errors, @Nullable String message) {
    var model = new HashMap<String, Object>();
    model.put("name", name);
    model.put("email", email);
    model.put("errors", errors);
    model.put("message", message);
    return CustomerPages.show("shop/register", status, model);
  }

  private ModelAndView passwordPage(
      int status, @Nullable String next, Errors errors, @Nullable String message) {
    var model = new HashMap<String, Object>();
    model.put("next", next);
    model.put("errors", errors);
    model.put("message", message);
    return CustomerPages.show("shop/password", status, model);
  }
}
