package com.bouquet.web;

import com.bouquet.shared.SessionToken;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.web.csrf.CsrfTokenRepository;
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

  LoginCookies(CookieSettings cookieSettings, CsrfTokenRepository csrfTokens) {
    this.cookieSettings = cookieSettings;
    this.csrfTokens = csrfTokens;
  }

  /** ログインの番号を渡し、CSRF の印も新しくします（NFR4.5、NFR5.5）。 */
  public void open(HttpServletRequest request, HttpServletResponse response, SessionToken token) {
    ResponseCookie.ResponseCookieBuilder cookie = ResponseCookie.from(COOKIE_NAME, token.value());
    cookieSettings.applyTo(cookie);
    response.addHeader(HttpHeaders.SET_COOKIE, cookie.build().toString());
    csrfTokens.saveToken(csrfTokens.generateToken(request), request, response);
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
