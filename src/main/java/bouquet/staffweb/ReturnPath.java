package bouquet.staffweb;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/** ログインの後に進む先（NFR3.6）。登録された社内の画面だけを受け付ける。 */
@Component
class ReturnPath {
  /** 進む先がないときの画面（S8）。 */
  static final String HOME = "/basic-info/products";

  private final Routes routes;

  ReturnPath(Routes routes) {
    this.routes = routes;
  }

  /** 進んでよい場所ならそのまま、ほかは S8 を返す。 */
  String resolve(@Nullable String next) {
    return isScreen(next) ? next : HOME;
  }

  /** path に、進む先を付ける。進んでよい場所でなければ付けない。 */
  String append(String path, @Nullable String next) {
    if (!isScreen(next)) {
      return path;
    }
    var separator = path.contains("?") ? "&" : "?";
    return path + separator + "next=" + URLEncoder.encode(next, StandardCharsets.UTF_8);
  }

  private boolean isScreen(@Nullable String next) {
    if (next == null || !next.startsWith("/") || next.startsWith("//") || next.startsWith("/\\")) {
      return false;
    }
    URI uri;
    try {
      uri = URI.create(next);
    } catch (IllegalArgumentException e) {
      // 空白や改行など、場所に使えない文字がある。
      return false;
    }
    return !uri.isAbsolute()
        && uri.getRawAuthority() == null
        && uri.getRawPath() != null
        && routes.isScreen(uri.getRawPath());
  }
}
