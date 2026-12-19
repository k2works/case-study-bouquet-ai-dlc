package com.example.bouquet.staffui;

import com.example.bouquet.shared.JapanClock;
import com.example.bouquet.shared.SecretText;
import com.example.bouquet.shared.operationlog.OperationLog;
import com.example.bouquet.staffaccess.application.LoginResult;
import com.example.bouquet.staffaccess.application.SessionCheck;
import com.example.bouquet.staffaccess.application.StaffAccess;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

/** S1 ログインと、ログアウト（W2）。 */
@Controller
class LoginController {

  private static final String VIEW = "staffui/login";

  private final StaffAccess staffAccess;
  private final StaffCookies cookies;
  private final JapanClock clock;
  private final OperationLog operationLog;

  LoginController(
      StaffAccess staffAccess, StaffCookies cookies, JapanClock clock, OperationLog operationLog) {
    this.staffAccess = staffAccess;
    this.cookies = cookies;
    this.clock = clock;
    this.operationLog = operationLog;
  }

  @GetMapping(StaffAddresses.LOGIN)
  ModelAndView showLogin(HttpServletRequest request) {
    SessionCheck check = staffAccess.checkSession(cookies.sessionId(request), clock.now());
    return check instanceof SessionCheck.Active
        ? SeeOther.to(StaffAddresses.ORDERS)
        : new ModelAndView(VIEW);
  }

  @PostMapping(StaffAddresses.LOGIN)
  ModelAndView login(
      @RequestParam(defaultValue = "") String loginName,
      @RequestParam(defaultValue = "") String password,
      HttpServletRequest request,
      HttpServletResponse response) {
    LoginResult result;
    try {
      result = staffAccess.login(loginName, SecretText.of(password), clock.now());
    } catch (RuntimeException fault) {
      // 入力を残して同じ画面を示すために、ここで受け止める（BR9.2）
      operationLog.fault("login", fault);
      ModelAndView screen = loginAgain(loginName, "fault");
      screen.setStatus(HttpStatus.INTERNAL_SERVER_ERROR);
      return screen.addObject("inquiryNumber", operationLog.currentId());
    }
    return switch (result) {
      case LoginResult.LoggedIn loggedIn -> {
        cookies.start(loggedIn.session().sessionId(), request, response);
        operationLog.done("login");
        yield SeeOther.to(StaffAddresses.ORDERS);
      }
      case LoginResult.Rejected _ -> {
        operationLog.rejectedLogin("login");
        yield loginAgain(loginName, "rejected");
      }
    };
  }

  @PostMapping(StaffAddresses.LOGOUT)
  ModelAndView logout(HttpServletRequest request, HttpServletResponse response) {
    staffAccess.logout(cookies.sessionId(request));
    cookies.end(request, response);
    operationLog.done("logout");
    return SeeOther.to(StaffAddresses.LOGIN);
  }

  private static ModelAndView loginAgain(String loginName, String problem) {
    return new ModelAndView(VIEW).addObject("loginName", loginName).addObject("problem", problem);
  }
}
