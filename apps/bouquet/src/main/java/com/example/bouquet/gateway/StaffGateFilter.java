package com.example.bouquet.gateway;

import com.example.bouquet.shared.JapanClock;
import com.example.bouquet.staffaccess.application.SessionCheck;
import com.example.bouquet.staffaccess.application.StaffAccess;
import com.example.bouquet.staffui.StaffAddresses;
import com.example.bouquet.staffui.StaffCookies;
import com.example.bouquet.staffui.StaffScreenAdvice;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.OffsetDateTime;
import org.springframework.web.filter.OncePerRequestFilter;

/** 一覧にないアドレスは、ログイン中のスタッフだけを通す（SD1、BR8.1）。ほかは、知らない答えも故障も含めて通さない。 */
final class StaffGateFilter extends OncePerRequestFilter {

  private final PublicAddresses publicAddresses;
  private final StaffAccess staffAccess;
  private final StaffCookies cookies;
  private final JapanClock clock;

  StaffGateFilter(
      PublicAddresses publicAddresses,
      StaffAccess staffAccess,
      StaffCookies cookies,
      JapanClock clock) {
    this.publicAddresses = publicAddresses;
    this.staffAccess = staffAccess;
    this.cookies = cookies;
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
    SessionCheck check = staffAccess.checkSession(cookies.sessionId(request), now);
    request.removeAttribute(EntryFilter.ENTRY_OPERATION);
    if (check instanceof SessionCheck.Active active) {
      request.setAttribute(StaffScreenAdvice.SESSION, active.session());
      request.setAttribute(StaffScreenAdvice.NOW, now);
      chain.doFilter(request, response);
    } else {
      response.setStatus(HttpServletResponse.SC_SEE_OTHER);
      response.setHeader("Location", StaffAddresses.LOGIN);
    }
  }
}
