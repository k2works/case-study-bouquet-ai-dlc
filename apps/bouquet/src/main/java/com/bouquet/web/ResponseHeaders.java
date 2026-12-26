package com.bouquet.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.security.web.header.HeaderWriter;

/** すべての応答に付ける見出しです（security-design.md）。 */
class ResponseHeaders implements HeaderWriter {

  static final String STATIC_FILES = "/assets/";

  private static final String CONTENT_SECURITY_POLICY =
      "default-src 'self'; object-src 'none'; base-uri 'none'; form-action 'self';"
          + " frame-ancestors 'none'";

  @Override
  public void writeHeaders(HttpServletRequest request, HttpServletResponse response) {
    response.setHeader("Content-Security-Policy", CONTENT_SECURITY_POLICY);
    response.setHeader("X-Content-Type-Options", "nosniff");
    response.setHeader("Referrer-Policy", "same-origin");
    if (!isFoundStaticFile(request, response)) {
      response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
    }
  }

  /** 見た目と JavaScript のファイルは個人情報を含まないので、ブラウザーに残せます。 */
  private static boolean isFoundStaticFile(
      HttpServletRequest request, HttpServletResponse response) {
    return request.getRequestURI().startsWith(STATIC_FILES)
        && response.getStatus() < HttpServletResponse.SC_BAD_REQUEST;
  }
}
