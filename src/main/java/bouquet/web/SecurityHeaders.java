package bouquet.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * すべての応答に付ける、守りのヘッダー（NFR3.28、NFR3.29）。
 *
 * <p>経路で Referrer-Policy を選ぶ。検索の語や得意先の画面から、ほかの場所へ場所の文字を渡さないため、S6、S9、得意先の画面には no-referrer を付ける。
 */
public final class SecurityHeaders {
  static final String CONTENT_SECURITY_POLICY =
      "default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self';"
          + " object-src 'none'; base-uri 'none'; form-action 'self'; frame-ancestors 'none'";

  private SecurityHeaders() {}

  static void add(HttpServletRequest request, HttpServletResponse response) {
    var path = request.getRequestURI();
    response.setHeader("Content-Security-Policy", CONTENT_SECURITY_POLICY);
    response.setHeader("X-Content-Type-Options", "nosniff");
    response.setHeader("Referrer-Policy", referrerPolicyOf(path));
    if (!path.startsWith(Paths.ASSETS)) {
      response.setHeader("Cache-Control", "no-store");
    }
  }

  /** 検索の語を扱う社内の画面（S6 の /orders、S9 の /customers）と、得意先の画面は no-referrer。 */
  public static String referrerPolicyOf(String path) {
    return isPrivate(path, "/shop")
            || isPrivate(path, "/orders")
            || isPrivate(path, "/customers")
            || isPrivate(path, "/bundling")
        ? "no-referrer"
        : "same-origin";
  }

  private static boolean isPrivate(String path, String root) {
    return path.equals(root) || path.startsWith(root + "/");
  }
}
