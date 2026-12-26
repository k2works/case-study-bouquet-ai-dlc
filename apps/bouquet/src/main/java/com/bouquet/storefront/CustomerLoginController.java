package com.bouquet.storefront;

import static com.bouquet.storefront.StorefrontPages.RETURNS;
import static com.bouquet.storefront.StorefrontPages.page;
import static com.bouquet.storefront.StorefrontPages.redirect;

import com.bouquet.accounts.screen.AccountsScreen;
import com.bouquet.accounts.screen.Credentials;
import com.bouquet.accounts.screen.CustomerRegistration;
import com.bouquet.accounts.screen.LoginTicket;
import com.bouquet.catalog.BouquetSnapshot;
import com.bouquet.shared.DemoLogin;
import com.bouquet.shared.Result;
import com.bouquet.shared.SessionToken;
import com.bouquet.web.AccountField;
import com.bouquet.web.FieldErrors;
import com.bouquet.web.FormInput;
import com.bouquet.web.LoginCookies;
import com.bouquet.web.LoginNotice;
import com.bouquet.web.Pages;
import com.bouquet.web.ReturnAddress;
import com.bouquet.web.ReturnAddresses;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Controller;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/** 得意先のログイン（S-08）、会員登録（S-09）、ログアウトです。戻り先を引き継ぎます（BR4.1、BR10.6）。 */
@Controller
class CustomerLoginController {

  private static final String LOGIN = "login";
  private static final String REGISTER = "register";

  private final StorefrontPages pages;
  private final AccountsScreen accounts;
  private final LoginCookies cookies;
  private final ObjectProvider<DemoLogin> demoLogin;

  CustomerLoginController(
      StorefrontPages pages,
      AccountsScreen accounts,
      LoginCookies cookies,
      ObjectProvider<DemoLogin> demoLogin) {
    this.pages = pages;
    this.accounts = accounts;
    this.cookies = cookies;
    this.demoLogin = demoLogin;
  }

  @GetMapping("/login")
  ModelAndView login(@RequestParam MultiValueMap<String, String> query) {
    FormInput sent = FormInput.of(query);
    BouquetChoice choice = BouquetChoice.in(returnIn(sent));
    Result<BouquetSnapshot> bouquet = chosenBouquet(choice);
    if (bouquet instanceof Result.Failed) {
      return Pages.failure();
    }
    ModelAndView screen =
        form(LOGIN, returnIn(sent), FormInput.empty())
            .addObject("bouquetName", nameOf(bouquet))
            .addObject("notice", LoginNotice.textOf(sent.get(LoginNotice.PARAMETER)));
    // デモ起動のときだけ、架空の得意先のログイン名とパスワードを入れておく
    demoLogin.ifAvailable(demo -> {
      MultiValueMap<String, String> filled = new LinkedMultiValueMap<>();
      filled.add("email", demo.customerEmail());
      screen
          .addObject("form", FormInput.of(filled))
          .addObject("demoPassword", demo.customerPassword());
    });
    return screen;
  }

  @PostMapping("/login")
  ModelAndView login(
      SessionToken token,
      @RequestParam MultiValueMap<String, String> values,
      HttpServletRequest request,
      HttpServletResponse response) {
    FormInput form = FormInput.of(values);
    Result<LoginTicket> result =
        accounts.loginCustomer(token, new Credentials(form.get("email"), form.get("password")));
    ModelAndView next = enter(result, LOGIN, form, request, response);
    // 故障の後は、続けてデータベースを読みません（NFR8.12）
    return result instanceof Result.Refused
        ? next.addObject("bouquetName", nameOf(chosenBouquet(BouquetChoice.in(returnIn(form)))))
        : next;
  }

  @GetMapping("/register")
  ModelAndView register(@RequestParam MultiValueMap<String, String> query) {
    return form(REGISTER, returnIn(FormInput.of(query)), FormInput.empty());
  }

  @PostMapping("/register")
  ModelAndView register(
      SessionToken token,
      @RequestParam MultiValueMap<String, String> values,
      HttpServletRequest request,
      HttpServletResponse response) {
    FormInput form = FormInput.of(values);
    CustomerRegistration registration =
        new CustomerRegistration(
            form.get("name"), form.get("email"), form.get("phone"), form.get("password"));
    return enter(accounts.registerCustomer(token, registration), REGISTER, form, request, response);
  }

  /** このブラウザーのログインだけを消します（BR11.1）。 */
  @PostMapping("/logout")
  ModelAndView logout(
      SessionToken token, HttpServletRequest request, HttpServletResponse response) {
    if (accounts.logout(token) instanceof Result.Failed) {
      return Pages.logoutFailure("/logout");
    }
    cookies.close(request, response);
    return redirect(ReturnAddresses.withReturn("/", ReturnAddress.NONE, LoginNotice.LOGGED_OUT));
  }

  /** 成功なら、番号を渡して、戻り先へ進みます。戻り先がなければ商品一覧です。ほかは、入力を残して同じ画面を出します。 */
  private ModelAndView enter(
      Result<LoginTicket> result,
      String template,
      FormInput form,
      HttpServletRequest request,
      HttpServletResponse response) {
    ReturnAddress returnAddress = returnIn(form);
    if (result instanceof Result.Ok<LoginTicket>(LoginTicket ticket)) {
      cookies.open(request, response, ticket.token());
      return redirect(returnAddress.isPresent() ? returnAddress.address() : "/");
    }
    return FieldErrors.show(result, AccountField.TEXTS, form(template, returnAddress, form));
  }

  private static ReturnAddress returnIn(FormInput form) {
    return RETURNS.accept(form.get(ReturnAddresses.PARAMETER));
  }

  private Result<BouquetSnapshot> chosenBouquet(BouquetChoice choice) {
    return choice.isPresent() ? pages.chosenBouquet(choice) : Result.ok(null);
  }

  private static String nameOf(Result<BouquetSnapshot> result) {
    return result instanceof Result.Ok<BouquetSnapshot>(BouquetSnapshot bouquet) && bouquet != null
        ? bouquet.name()
        : null;
  }

  private static ModelAndView form(String template, ReturnAddress returnAddress, FormInput form) {
    return page(template, Visitor.NOT_LOGGED_IN)
        .addObject("returnAddress", returnAddress.address())
        .addObject("loginLink", RETURNS.login(returnAddress, null))
        .addObject("registerLink", ReturnAddresses.withReturn("/register", returnAddress, null))
        .addObject("form", form);
  }
}
