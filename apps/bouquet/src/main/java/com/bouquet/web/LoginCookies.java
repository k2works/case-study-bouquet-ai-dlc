package com.bouquet.web;

import com.bouquet.shared.SessionToken;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseCookie.ResponseCookieBuilder;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestHandler;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.util.WebUtils;

/** ログインの番号を、Cookie で受け渡しします。画面の処理は、引数に {@link SessionToken} を書くだけで受け取れます。 */
@Component
public class LoginCookies implements HandlerMethodArgumentResolver, WebMvcConfigurer {

  private static final String COOKIE_NAME = "BOUQUET_SESSION";

  private final CookieSettings cookieSettings;
  private final CsrfTokenRepository csrfTokens;
  private final CsrfTokenRequestHandler csrfHandler;

  LoginCookies(
      CookieSettings cookieSettings,
      CsrfTokenRepository csrfTokens,
      CsrfTokenRequestHandler csrfHandler) {
    this.cookieSettings = cookieSettings;
    this.csrfTokens = csrfTokens;
    this.csrfHandler = csrfHandler;
  }

  /** ログインの番号を渡し、CSRF の印も新しくします（NFR4.5、NFR5.5）。 */
  public void open(HttpServletRequest request, HttpServletResponse response, SessionToken token) {
    replace(request, response, ResponseCookie.from(COOKIE_NAME, token.value()));
  }

  /** ログインの番号の Cookie を消し、CSRF の印も新しくします（BR11.1）。 */
  public void close(HttpServletRequest request, HttpServletResponse response) {
    replace(request, response, ResponseCookie.from(COOKIE_NAME, "").maxAge(0));
  }

  private void replace(
      HttpServletRequest request, HttpServletResponse response, ResponseCookieBuilder cookie) {
    cookieSettings.applyTo(cookie);
    response.addHeader(HttpHeaders.SET_COOKIE, cookie.build().toString());
    CsrfToken csrf = csrfTokens.generateToken(request);
    csrfTokens.saveToken(csrf, request, response);
    // 移らずに同じ応答で画面を出すときも、新しい印を画面に書くためです
    csrfHandler.handle(request, response, () -> csrf);
  }

  @Override
  public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
    resolvers.add(this);
  }

  @Override
  public boolean supportsParameter(MethodParameter parameter) {
    return parameter.getParameterType() == SessionToken.class;
  }

  @Override
  public SessionToken resolveArgument(
      MethodParameter parameter,
      ModelAndViewContainer container,
      NativeWebRequest webRequest,
      WebDataBinderFactory binderFactory) {
    Cookie cookie =
        WebUtils.getCookie(webRequest.getNativeRequest(HttpServletRequest.class), COOKIE_NAME);
    return cookie == null ? SessionToken.NONE : new SessionToken(cookie.getValue());
  }
}
