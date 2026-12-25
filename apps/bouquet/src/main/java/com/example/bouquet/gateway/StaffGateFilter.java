package com.example.bouquet.gateway;

import com.example.bouquet.shared.JapanClock;
import com.example.bouquet.staffaccess.application.SessionCheck;
import com.example.bouquet.staffaccess.application.StaffAccess;
import com.example.bouquet.staffui.EndedSessions;
import com.example.bouquet.staffui.StaffAddresses;
import com.example.bouquet.staffui.StaffCookies;
import com.example.bouquet.staffui.StaffScreenAdvice;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.time.OffsetDateTime;
import org.springframework.web.filter.OncePerRequestFilter;

/** 一覧にないアドレスは、ログイン中のスタッフだけを通す（SD1、BR8.1）。ほかは、知らない答えも故障も含めて通さない。 */
final class StaffGateFilter extends OncePerRequestFilter {

  /** ログイン中の答えに付ける、残りの時間（ミリ秒）の見出し（SD38）。 */
  static final String REMAINING_HEADER = "Bouquet-Session-Remaining";

  private final PublicAddresses publicAddresses;
  private final StaffAccess staffAccess;
  private final StaffCookies cookies;
  private final EndedSessions endedSessions;
  private final JapanClock clock;

  StaffGateFilter(
      PublicAddresses publicAddresses,
      StaffAccess staffAccess,
      StaffCookies cookies,
      EndedSessions endedSessions,
      JapanClock clock) {
    this.publicAddresses = publicAddresses;
    this.staffAccess = staffAccess;
    this.cookies = cookies;
    this.endedSessions = endedSessions;
    this.clock = clock;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    if (publicAddresses.contains(request)) {
      chain.doFilter(request, response);
      return;
    }
    // 故障のときは例外のまま外へ出し、いちばん外側の入り口が「もう一度お試しください」を示す
    request.setAttribute(EntryFilter.ENTRY_OPERATION, "checkSession");
    OffsetDateTime now = clock.now();
    String sessionId = cookies.sessionId(request);
    SessionCheck check = staffAccess.checkSession(sessionId, now);
    request.removeAttribute(EntryFilter.ENTRY_OPERATION);
    switch (check) {
      case SessionCheck.Active active -> {
        long remaining = Duration.between(now, active.session().expiresAt()).toMillis();
        // 中身を書き始める前に、残りの時間の見出しを付ける（SD38）
        response.setHeader(REMAINING_HEADER, Long.toString(remaining));
        request.setAttribute(StaffScreenAdvice.SESSION, active.session());
        request.setAttribute(StaffScreenAdvice.NOW, now);
        request.setAttribute(StaffScreenAdvice.REMAINING, remaining);
        chain.doFilter(request, response);
      }
      case SessionCheck.Expired _ ->
          moveToLogin(sessionId, StaffAddresses.LOGIN_EXPIRED, request, response);
      case SessionCheck.NotLoggedIn _ ->
          moveToLogin(sessionId, StaffAddresses.LOGIN, request, response);
    }
  }

  /** 内容を返さずに S1 に移す。印が届いていたときだけ、クッキーと預かった写真を片付ける（BR34.2、BR34.10）。 */
  private void moveToLogin(
      String sessionId, String location, HttpServletRequest request, HttpServletResponse response) {
    if (sessionId != null) {
      cookies.end(request, response);
      endedSessions.forget(sessionId);
    }
    response.setStatus(HttpServletResponse.SC_SEE_OTHER);
    response.setHeader("Location", location);
  }
}
