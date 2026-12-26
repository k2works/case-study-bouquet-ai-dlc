package com.bouquet.staffconsole;

import com.bouquet.accounts.screen.AccountsScreen;
import com.bouquet.accounts.screen.Credentials;
import com.bouquet.accounts.screen.LoginTicket;
import com.bouquet.shared.Result;
import com.bouquet.shared.SessionToken;
import com.bouquet.web.Alert;
import com.bouquet.web.FormInput;
import com.bouquet.web.LoginCookies;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Controller;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/** スタッフのログイン（S-10）です。 */
@Controller
class StaffLoginController {

  private final StaffPages pages;
  private final AccountsScreen accounts;
  private final LoginCookies cookies;

  StaffLoginController(StaffPages pages, AccountsScreen accounts, LoginCookies cookies) {
    this.pages = pages;
    this.accounts = accounts;
    this.cookies = cookies;
  }

  @GetMapping("/staff/login")
  ModelAndView login() {
    return form(FormInput.empty());
  }

  @PostMapping("/staff/login")
  ModelAndView login(
      SessionToken token,
      @RequestParam MultiValueMap<String, String> values,
      HttpServletRequest request,
      HttpServletResponse response) {
    FormInput form = FormInput.of(values);
    Result<LoginTicket> result =
        accounts.loginStaff(token, new Credentials(form.get("email"), form.get("password")));
    if (result instanceof Result.Ok<LoginTicket>(LoginTicket ticket)) {
      cookies.open(request, response, ticket.token());
      return pages.firstScreen(ticket.operator());
    }
    return Alert.of(result).addTo(form(form));
  }

  private static ModelAndView form(FormInput form) {
    return new ModelAndView("staff/login").addObject("form", form);
  }
}
