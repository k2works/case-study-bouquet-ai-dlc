package com.example.bouquet.gateway;

import com.example.bouquet.shared.operationlog.OperationLog;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerMapping;

/** いちばん外側の入り口。操作に番号を付け（OD1）、返事の設定を付け（SD5）、受け止められなかった故障を記録する（RD5）。 */
final class EntryFilter implements Filter {

  /** 操作の番号を、誤りの画面へ渡すときの名前。 */
  static final String OPERATION_ID = EntryFilter.class.getName() + ".operationId";

  /** 画面の受け付けに届く前にしていることの名前。故障の記録に使う。 */
  static final String ENTRY_OPERATION = EntryFilter.class.getName() + ".entryOperation";

  private static final String CONTENT_SECURITY_POLICY =
      "default-src 'none'; script-src 'self'; style-src 'self'; img-src 'self'; "
          + "connect-src 'self'; form-action 'self'; base-uri 'none'; frame-ancestors 'none'";

  private final OperationLog operationLog;

  EntryFilter(OperationLog operationLog) {
    this.operationLog = operationLog;
  }

  @Override
  public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
      throws IOException {
    HttpServletRequest httpRequest = (HttpServletRequest) request;
    HttpServletResponse httpResponse = (HttpServletResponse) response;
    addHeaders(httpResponse);
    beginOperation(httpRequest);
    try {
      chain.doFilter(request, response);
    } catch (IOException | ServletException | RuntimeException fault) {
      operationLog.fault(operationName(httpRequest), rootOf(fault));
      if (isFirstEntry(httpRequest) && !httpResponse.isCommitted()) {
        httpResponse.sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
      }
    } finally {
      operationLog.end();
    }
  }

  private void beginOperation(HttpServletRequest request) {
    if (request.getAttribute(OPERATION_ID) instanceof String id) {
      operationLog.resume(id);
    } else {
      request.setAttribute(OPERATION_ID, operationLog.begin());
    }
  }

  private static void addHeaders(HttpServletResponse response) {
    response.setHeader("Content-Security-Policy", CONTENT_SECURITY_POLICY);
    response.setHeader("X-Frame-Options", "DENY");
    response.setHeader("X-Content-Type-Options", "nosniff");
    response.setHeader("Referrer-Policy", "same-origin");
    response.setHeader("Cache-Control", "no-store");
  }

  private static boolean isFirstEntry(HttpServletRequest request) {
    return request.getDispatcherType() == DispatcherType.REQUEST;
  }

  private static String operationName(HttpServletRequest request) {
    if (request.getAttribute(ENTRY_OPERATION) instanceof String name) {
      return name;
    }
    return request.getAttribute(HandlerMapping.BEST_MATCHING_HANDLER_ATTRIBUTE)
            instanceof HandlerMethod handler
        ? handler.getMethod().getName()
        : "receiveRequest";
  }

  /** 枠組みが包んだだけの例外を外す。 */
  private static Throwable rootOf(Exception fault) {
    return fault instanceof ServletException && fault.getCause() != null ? fault.getCause() : fault;
  }
}
