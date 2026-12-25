package com.example.bouquet.gateway;

import com.example.bouquet.shared.JapanClock;
import com.example.bouquet.shared.operationlog.OperationLog;
import com.example.bouquet.shared.operationlog.OperationLog.Reason;
import com.example.bouquet.staffaccess.application.StaffAccess;
import com.example.bouquet.staffui.EndedSessions;
import com.example.bouquet.staffui.StaffCookies;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.XorCsrfTokenRequestAttributeHandler;
import org.springframework.security.web.firewall.RequestRejectedHandler;

/** 入り口の組み立て。量、ログイン中か、操作の確かめの値の順に調べる（SD1、SD3、SD4）。 */
@Configuration
class GatewayConfiguration {

  @Bean
  PublicAddresses publicAddresses() {
    return new PublicAddresses(PublicAddresses.ALL);
  }

  @Bean
  FilterRegistrationBean<EntryFilter> entryFilter(OperationLog operationLog) {
    FilterRegistrationBean<EntryFilter> registration =
        new FilterRegistrationBean<>(new EntryFilter(operationLog));
    registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
    registration.setDispatcherTypes(DispatcherType.REQUEST, DispatcherType.ERROR);
    return registration;
  }

  @Bean
  CsrfTokenRepository csrfTokenRepository() {
    CookieCsrfTokenRepository repository = new CookieCsrfTokenRepository();
    repository.setCookieName("bouquet-csrf");
    repository.setCookiePath("/");
    // PC の中だけで使い、通信を暗号化しないので、Secure は付けない（SD3）
    repository.setCookieCustomizer(
        cookie -> cookie.httpOnly(true).sameSite("Strict").secure(false));
    return repository;
  }

  @Bean
  RequestRejectedHandler requestRejectedHandler(OperationLog operationLog) {
    return (request, response, rejected) -> {
      if (request.getDispatcherType() == DispatcherType.REQUEST) {
        operationLog.refusedRequest(Reason.MALFORMED_ADDRESS);
        response.sendError(HttpServletResponse.SC_BAD_REQUEST);
      }
    };
  }

  /** Spring Security のログイン画面、合言葉、状態の保存は使わない。返事の設定は EntryFilter が付ける。 */
  @Bean
  SecurityFilterChain entryChain(
      HttpSecurity http,
      PublicAddresses publicAddresses,
      StaffAccess staffAccess,
      StaffCookies cookies,
      EndedSessions endedSessions,
      JapanClock clock,
      CsrfTokenRepository csrfTokenRepository,
      OperationLog operationLog) {
    XorCsrfTokenRequestAttributeHandler csrfHandler = new XorCsrfTokenRequestAttributeHandler();
    // 画面を書き出す前に必ずクッキーを渡せるように、値をすぐに用意する
    csrfHandler.setCsrfRequestAttributeName(null);
    return http.headers(AbstractHttpConfigurer::disable)
        .formLogin(AbstractHttpConfigurer::disable)
        .httpBasic(AbstractHttpConfigurer::disable)
        .logout(AbstractHttpConfigurer::disable)
        .requestCache(AbstractHttpConfigurer::disable)
        .sessionManagement(
            session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .csrf(csrf ->
            csrf.csrfTokenRepository(csrfTokenRepository).csrfTokenRequestHandler(csrfHandler))
        .exceptionHandling(handling ->
            handling.accessDeniedHandler((request, response, denied) -> {
              operationLog.refusedRequest(Reason.CSRF_MISMATCH);
              response.sendError(HttpServletResponse.SC_FORBIDDEN);
            }))
        .addFilterBefore(new RequestSizeFilter(operationLog), CsrfFilter.class)
        .addFilterBefore(
            new StaffGateFilter(publicAddresses, staffAccess, cookies, endedSessions, clock),
            CsrfFilter.class)
        .build();
  }
}
