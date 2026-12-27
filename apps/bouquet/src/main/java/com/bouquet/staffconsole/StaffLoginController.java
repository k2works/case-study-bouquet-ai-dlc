package com.bouquet.staffconsole;

import com.bouquet.accounts.screen.AccountsScreen;
import com.bouquet.accounts.screen.Credentials;
import com.bouquet.accounts.screen.LoginTicket;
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

/** スタッフのログイン（S-10）とログアウトです。 */
@Controller
class StaffLoginController {

  private final StaffPages pages;
  private final AccountsScreen accounts;
  private final LoginCookies cookies;
  private final ObjectProvider<DemoLogin> demoLogin;

  StaffLoginController(
      StaffPages pages,
      AccountsScreen accounts,
      LoginCookies cookies,
      ObjectProvider<DemoLogin> demoLogin) {
    this.pages = pages;
    this.accounts = accounts;
    this.cookies = cookies;
    this.demoLogin = demoLogin;
  }

  @GetMapping("/staff/login")
  ModelAndView login(@RequestParam MultiValueMap<String, String> query) {
    FormInput sent = FormInput.of(query);
    ModelAndView screen =
        form(returnIn(sent), FormInput.empty())
            .addObject("notice", LoginNotice.textOf(sent.get(LoginNotice.PARAMETER)));
    // デモ起動のときだけ、架空のスタッフのログイン名とパスワードを入れておく
    demoLogin.ifAvailable(demo -> {
      MultiValueMap<String, String> filled = new LinkedMultiValueMap<>();
      filled.add("email", demo.email());
      screen.addObject("form", FormInput.of(filled)).addObject("demoPassword", demo.password());
    });
    return screen;
  }

  /** 成功なら、戻り先か、使える最初の画面へ進みます（BR10.6、BR6.2）。 */
  @PostMapping("/staff/login")
  ModelAndView login(
      SessionToken token,
      @RequestParam MultiValueMap<String, String> values,
      HttpServletRequest request,
      HttpServletResponse response) {
    FormInput form = FormInput.of(values);
    ReturnAddress returnAddress = returnIn(form);
    Result<LoginTicket> result =
        accounts.loginStaff(token, new Credentials(form.get("email"), form.get("password")));
    if (result instanceof Result.Ok<LoginTicket>(LoginTicket ticket)) {
      cookies.open(request, response, ticket.token());
      return returnAddress.isPresent()
          ? new ModelAndView("redirect:" + returnAddress.address())
          : pages.firstScreen(ticket);
    }
    return FieldErrors.show(result, AccountField.TEXTS, form(returnAddress, form));
  }

  /** このブラウザーのログインだけを消します（BR11.1）。 */
  @PostMapping("/staff/logout")
  ModelAndView logout(
      SessionToken token, HttpServletRequest request, HttpServletResponse response) {
    if (accounts.logout(token) instanceof Result.Failed) {
      return Pages.logoutFailure("/staff/logout");
    }
    cookies.close(request, response);
    return new ModelAndView(
        "redirect:" + StaffMenu.RETURNS.login(ReturnAddress.NONE, LoginNotice.LOGGED_OUT));
  }

  private static ReturnAddress returnIn(FormInput form) {
    return StaffMenu.RETURNS.accept(form.get(ReturnAddresses.PARAMETER));
  }

  private static ModelAndView form(ReturnAddress returnAddress, FormInput form) {
    return new ModelAndView("staff/login")
        .addObject("returnAddress", returnAddress.address())
        .addObject("form", form);
  }
}
