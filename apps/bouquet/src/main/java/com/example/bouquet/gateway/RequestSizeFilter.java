package com.example.bouquet.gateway;

import com.example.bouquet.shared.operationlog.OperationLog;
import com.example.bouquet.shared.operationlog.OperationLog.Reason;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.web.filter.OncePerRequestFilter;

/** 届いた量が多すぎるか、長さが示されていなければ、中身を読む前に断る（SD4）。 */
final class RequestSizeFilter extends OncePerRequestFilter {

  private static final long MAX_BYTES = 100L * 1024;
  private static final Set<String> WITHOUT_BODY = Set.of("GET", "HEAD", "OPTIONS");

  private final OperationLog operationLog;

  RequestSizeFilter(OperationLog operationLog) {
    this.operationLog = operationLog;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    if (request.getContentLengthLong() > MAX_BYTES || hidesLength(request)) {
      operationLog.refusedRequest(Reason.TOO_LARGE);
      response.sendError(HttpStatus.CONTENT_TOO_LARGE.value());
      return;
    }
    chain.doFilter(request, response);
  }

  private static boolean hidesLength(HttpServletRequest request) {
    boolean mayHaveBody =
        !WITHOUT_BODY.contains(request.getMethod())
            || request.getHeader("Transfer-Encoding") != null;
    return mayHaveBody && request.getContentLengthLong() < 0;
  }
}
