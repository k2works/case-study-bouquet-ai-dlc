package com.bouquet.web;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.http.HttpMethod;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestHandler;
import org.springframework.security.web.csrf.XorCsrfTokenRequestAttributeHandler;
import org.springframework.security.web.firewall.RequestRejectedHandler;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

/**
 * 知っているアドレスか、CSRF の印が合うかを確かめ、応答の見出しを付けます（security-design.md）。
 *
 * <p>誰が使えるかは、ここでは決めません。業務の部品の入口が、呼ばれるたびに確かめます（ADR-006）。
 */
@Configuration(proxyBeanMethods = false)
class WebSecurityConfiguration {

  private static final Set<String> READ_METHODS = Set.of("GET", "HEAD");

  private final ResponseHeaders responseHeaders = new ResponseHeaders();

  @Bean
  AllowedAddresses commonAddresses() {
    return AllowedAddresses.of(
        "GET /error",
        "GET /health",
        "GET /session",
        "POST /session/extend",
        "GET " + ResponseHeaders.STATIC_FILES + "**");
  }

  @Bean
  FilterRegistrationBean<RequestLogFilter> requestLogFilter() {
    FilterRegistrationBean<RequestLogFilter> registration =
        new FilterRegistrationBean<>(new RequestLogFilter());
    registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
    registration.setDispatcherTypes(DispatcherType.REQUEST, DispatcherType.ERROR);
    return registration;
  }

  @Bean
  CsrfTokenRepository csrfTokenRepository(CookieSettings cookieSettings) {
    CookieCsrfTokenRepository repository = new CookieCsrfTokenRepository();
    repository.setCookieCustomizer(cookieSettings::applyTo);
    return repository;
  }

  @Bean
  CsrfTokenRequestHandler csrfTokenRequestHandler() {
    XorCsrfTokenRequestAttributeHandler handler = new XorCsrfTokenRequestAttributeHandler();
    // 画面を送り始める前に印の Cookie を付けるため、印を後回しにせずに作らせます
    handler.setCsrfRequestAttributeName(null);
    return handler;
  }

  // 初期データを入れる操作は画面を出さずに起動するので、そのときは作りません
  @Bean
  @ConditionalOnWebApplication
  SecurityFilterChain securityFilterChain(
      HttpSecurity http,
      List<AllowedAddresses> lists,
      CsrfTokenRepository csrfTokens,
      CsrfTokenRequestHandler csrfHandler) {
    RequestMatcher allowed = matcherOf(lists);
    return http.sessionManagement(
            session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .requestCache(cache -> cache.disable())
        .logout(logout -> logout.disable())
        .headers(headers -> headers.defaultsDisabled().addHeaderWriter(responseHeaders))
        .csrf(csrf ->
            csrf.csrfTokenRepository(csrfTokens)
                .csrfTokenRequestHandler(csrfHandler)
                // 一覧にないアドレスは、印より先に「見つからない」とします
                .requireCsrfProtectionMatcher(request ->
                    !READ_METHODS.contains(request.getMethod()) && allowed.matches(request)))
        .authorizeHttpRequests(requests ->
            requests
                .dispatcherTypeMatchers(DispatcherType.ERROR)
                .permitAll()
                .requestMatchers(allowed)
                .permitAll()
                .anyRequest()
                .denyAll())
        .exceptionHandling(handling ->
            handling
                .authenticationEntryPoint((request, response, denied) -> notFound(response))
                .accessDeniedHandler(WebSecurityConfiguration::refuse))
        .build();
  }

  /** 「;」を含むアドレスなど、危ない形のものも「見つからない」とします。 */
  @Bean
  RequestRejectedHandler requestRejectedHandler() {
    return (request, response, rejected) -> {
      responseHeaders.writeHeaders(request, response);
      notFound(response);
    };
  }

  private static RequestMatcher matcherOf(List<AllowedAddresses> lists) {
    return new OrRequestMatcher(
        lists.stream()
            .flatMap(list -> list.addresses().stream())
            .flatMap(WebSecurityConfiguration::matchersOf)
            .toList());
  }

  private static Stream<RequestMatcher> matchersOf(AllowedAddresses.Address address) {
    Set<String> methods = "GET".equals(address.method()) ? READ_METHODS : Set.of(address.method());
    return methods.stream()
        .map(method ->
            PathPatternRequestMatcher.withDefaults()
                .matcher(HttpMethod.valueOf(method), address.pattern()));
  }

  private static void refuse(
      HttpServletRequest request, HttpServletResponse response, AccessDeniedException denied)
      throws IOException {
    if (denied instanceof CsrfException) {
      response.sendError(HttpServletResponse.SC_FORBIDDEN);
    } else {
      notFound(response);
    }
  }

  private static void notFound(HttpServletResponse response) throws IOException {
    response.sendError(HttpServletResponse.SC_NOT_FOUND);
  }
}
