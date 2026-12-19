package com.bouquet.storefront;

import static com.bouquet.storefront.StorefrontPages.page;
import static com.bouquet.storefront.StorefrontPages.redirect;

import com.bouquet.accounts.screen.AccountsScreen;
import com.bouquet.accounts.screen.Credentials;
import com.bouquet.accounts.screen.CustomerRegistration;
import com.bouquet.accounts.screen.LoginTicket;
import com.bouquet.catalog.BouquetSnapshot;
import com.bouquet.shared.Result;
import com.bouquet.shared.SessionToken;
import com.bouquet.web.Alert;
import com.bouquet.web.FormInput;
import com.bouquet.web.LoginCookies;
import com.bouquet.web.Pages;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Controller;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/** 得意先のログイン（S-08）と会員登録（S-09）です。選んだ花束を引き継ぎます（BR4.1）。 */
@Controller
class CustomerLoginController {

  private static final String LOGIN = "login";
  private static final String REGISTER = "register";

  private final StorefrontPages pages;
  private final AccountsScreen accounts;
  private final LoginCookies cookies;

  CustomerLoginController(StorefrontPages pages, AccountsScreen accounts, LoginCookies cookies) {
    this.pages = pages;
    this.accounts = accounts;
    this.cookies = cookies;
  }

  @GetMapping("/login")
  ModelAndView login(@RequestParam MultiValueMap<String, String> query) {
    BouquetChoice choice = BouquetChoice.in(FormInput.of(query));
    Result<BouquetSnapshot> bouquet = chosenBouquet(choice);
    return bouquet instanceof Result.Failed
        ? Pages.failure()
        : form(LOGIN, choice, FormInput.empty()).addObject("bouquetName", nameOf(bouquet));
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
    return enter(result, LOGIN, form, request, response);
  }

  @GetMapping("/register")
  ModelAndView register(@RequestParam MultiValueMap<String, String> query) {
    return form(REGISTER, BouquetChoice.in(FormInput.of(query)), FormInput.empty());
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

  /** 成功なら、番号を渡して、選んだ花束の注文へ進みます。ほかは、入力を残して同じ画面を出します。 */
  private ModelAndView enter(
      Result<LoginTicket> result,
      String template,
      FormInput form,
      HttpServletRequest request,
      HttpServletResponse response) {
    BouquetChoice choice = BouquetChoice.in(form);
    if (result instanceof Result.Ok<LoginTicket>(LoginTicket ticket)) {
      cookies.open(request, response, ticket.token());
      return redirect(choice.orderAddress());
    }
    return Alert.of(result).addTo(form(template, choice, form));
  }

  private Result<BouquetSnapshot> chosenBouquet(BouquetChoice choice) {
    return choice.isPresent() ? pages.chosenBouquet(choice) : Result.ok(null);
  }

  private static String nameOf(Result<BouquetSnapshot> result) {
    return result instanceof Result.Ok<BouquetSnapshot>(BouquetSnapshot bouquet) && bouquet != null
        ? bouquet.name()
        : null;
  }

  private static ModelAndView form(String template, BouquetChoice choice, FormInput form) {
    return page(template, Visitor.NOT_LOGGED_IN)
        .addObject("choice", choice)
        .addObject("form", form);
  }
}
