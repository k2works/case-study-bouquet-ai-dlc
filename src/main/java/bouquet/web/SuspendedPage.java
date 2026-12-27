package bouquet.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * 休止中の画面（BR48.1。NFR10.41）。状態の番号 503、Retry-After 300 秒、保存しない。理由を出さない。
 *
 * <p>文言は、社内向けと得意先向けの 2 つ、この 1 か所だけが持つ。保存場所もログインの状態も使わない。
 */
final class SuspendedPage {
  static final String STAFF_MESSAGE = "ただいま休止しています。管理者に連絡してください。";
  static final String CUSTOMER_MESSAGE = "ただいま休止しています。しばらくしてから、もう一度お試しください。";

  /** 再試行を勧める秒数。 */
  static final int RETRY_AFTER_SECONDS = 300;

  private SuspendedPage() {}

  static void write(HttpServletRequest request, HttpServletResponse response) throws IOException {
    var path = request.getRequestURI();
    var isCustomer = path.equals("/shop") || path.startsWith("/shop/");
    var message = isCustomer ? CUSTOMER_MESSAGE : STAFF_MESSAGE;
    response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
    response.setHeader("Retry-After", Integer.toString(RETRY_AFTER_SECONDS));
    response.setHeader("Cache-Control", "no-store");
    response.setContentType("text/html;charset=UTF-8");
    var body =
        """
        <!DOCTYPE html>
        <html lang="ja">
        <head><meta charset="UTF-8"><meta name="viewport" content="width=device-width, initial-scale=1"><title>休止中</title></head>
        <body>
        <main>
        <h1>休止中</h1>
        <p role="status">%s</p>
        </main>
        </body>
        </html>
        """
            .formatted(message);
    response.getOutputStream().write(body.getBytes(StandardCharsets.UTF_8));
  }
}
