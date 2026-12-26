package com.example.bouquet.staffui;

import com.example.bouquet.shared.DemoMode;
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
  private final PendingPhotos pendingPhotos;

  LoginController(
      StaffAccess staffAccess,
      StaffCookies cookies,
      JapanClock clock,
      OperationLog operationLog,
      PendingPhotos pendingPhotos) {
    this.staffAccess = staffAccess;
    this.cookies = cookies;
    this.clock = clock;
    this.operationLog = operationLog;
    this.pendingPhotos = pendingPhotos;
  }

  /**
   * ログイン中なら S2 に移る。終わっていて印が届いていれば、クッキーと預かった写真を片付ける（RD47）。30 分の文は、時間切れを受けたときか、理由の値がちょうど expired
   * のときだけ示す。値そのものは画面に渡さない（SD35、BR34.8）。
   */
  @GetMapping(StaffAddresses.LOGIN)
  ModelAndView showLogin(
      @RequestParam(required = false) String reason,
      HttpServletRequest request,
      HttpServletResponse response) {
    String sessionId = cookies.sessionId(request);
    SessionCheck check = staffAccess.checkSession(sessionId, clock.now());
    if (check instanceof SessionCheck.Active) {
      return SeeOther.to(StaffAddresses.ORDERS);
    }
    if (sessionId != null) {
      cookies.end(request, response);
      pendingPhotos.drop(sessionId);
    }
    boolean expired = check instanceof SessionCheck.Expired || "expired".equals(reason);
    ModelAndView screen = new ModelAndView(VIEW).addObject("expired", expired);
    // デモ起動のときだけ、架空のスタッフのログイン名とパスワードを入れておく
    DemoMode.login()
        .ifPresent(login ->
            screen.addObject("loginName", login.name()).addObject("demoSecret", login.secret()));
    return screen;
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
        // 同じスタッフの、前のログイン中の状態で預かった写真を捨てる（SC9）
        pendingPhotos.dropStaff(loggedIn.session().loginName());
        cookies.start(loggedIn.session().sessionId(), request, response);
        operationLog.done("login");
        yield SeeOther.to(StaffAddresses.ORDERS);
      }
      case LoginResult.Rejected _ -> {
        operationLog.rejectedLogin("login");
        yield loginAgain(loginName, "rejected");
      }
      // 止めていることの記録は StaffAccess が書く。残りの時間は示さない（SD35）
      case LoginResult.Suspended _ -> loginAgain(loginName, "suspended");
    };
  }

  @PostMapping(StaffAddresses.LOGOUT)
  ModelAndView logout(HttpServletRequest request, HttpServletResponse response) {
    String sessionId = cookies.sessionId(request);
    staffAccess.logout(sessionId);
    if (sessionId != null) {
      pendingPhotos.drop(sessionId);
    }
    cookies.end(request, response);
    operationLog.done("logout");
    return SeeOther.to(StaffAddresses.LOGIN);
  }

  private static ModelAndView loginAgain(String loginName, String problem) {
    return new ModelAndView(VIEW).addObject("loginName", loginName).addObject("problem", problem);
  }
}
