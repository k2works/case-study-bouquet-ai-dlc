package com.bouquet.web;

import com.bouquet.shared.EventLog;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import org.apache.tomcat.util.http.InvalidParameterException;
import org.slf4j.MDC;
import org.springframework.web.servlet.HandlerMapping;

/**
 * 最も外側で、問い合わせ番号を付け、呼び出しをログに残します（observability-design.md）。
 *
 * <p>業務の入口の外で起きた故障は、ここで 1 回だけログに残し、失敗の画面に替えます。
 */
class RequestLogFilter implements Filter {

  private static final String REQUEST_ID_ATTRIBUTE = RequestLogFilter.class.getName() + ".id";
  private static final String UNKNOWN_ADDRESS = "不明";

  /** 36 進で、ちょうど 8 文字になる範囲です。 */
  private static final long SMALLEST_ID = 78_364_164_096L;

  private static final long ID_LIMIT = SMALLEST_ID * Character.MAX_RADIX;

  @Override
  public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
      throws IOException {
    try (var _ = MDC.putCloseable(Pages.REQUEST_ID, requestIdOf(request))) {
      if (request.getDispatcherType() == DispatcherType.REQUEST) {
        long startedAt = System.nanoTime();
        handle((HttpServletRequest) request, (HttpServletResponse) response, chain);
        EventLog.request(
            ((HttpServletRequest) request).getMethod(),
            addressPatternOf(request),
            ((HttpServletResponse) response).getStatus(),
            TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt));
      } else {
        handle((HttpServletRequest) request, (HttpServletResponse) response, chain);
      }
    }
  }

  private static void handle(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws IOException {
    try {
      chain.doFilter(request, response);
    } catch (IOException | ServletException | RuntimeException failure) {
      Throwable cause = rootOf(failure);
      int status = HttpServletResponse.SC_INTERNAL_SERVER_ERROR;
      if (cause instanceof InvalidParameterException unreadable) {
        status = unreadable.getErrorCode();
      } else {
        EventLog.fault("web.request", cause);
      }
      if (!response.isCommitted()) {
        response.sendError(status);
      }
    }
  }

  /** 骨組みが包んだ例外から、元の例外を取り出します。 */
  private static Throwable rootOf(Exception failure) {
    return failure instanceof ServletException wrapped && wrapped.getRootCause() != null
        ? wrapped.getRootCause()
        : failure;
  }

  /** 失敗の画面への転送では、元の呼び出しと同じ番号を使います。ブラウザーが送った番号は使いません。 */
  private static String requestIdOf(ServletRequest request) {
    if (request.getAttribute(REQUEST_ID_ATTRIBUTE) instanceof String id) {
      return id;
    }
    String id =
        Long.toString(
            ThreadLocalRandom.current().nextLong(SMALLEST_ID, ID_LIMIT), Character.MAX_RADIX);
    request.setAttribute(REQUEST_ID_ATTRIBUTE, id);
    return id;
  }

  /** アドレスの値は残しません。型が分からないアドレスは「不明」とします。 */
  private static String addressPatternOf(ServletRequest request) {
    Object pattern = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
    return pattern == null ? UNKNOWN_ADDRESS : pattern.toString();
  }
}
