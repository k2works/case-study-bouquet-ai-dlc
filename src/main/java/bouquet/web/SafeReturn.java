package bouquet.web;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * ログインの後に進む先の判定（NFR3.6、NFR3.30）。登録された画面（社内の Screen、得意先の CustomerScreen）の経路だけを受け付ける。
 *
 * <p>外の場所、{@code //} で始まるもの、絶対の場所は受け付けない。
 */
@Component
public class SafeReturn {
  private final Routes routes;

  SafeReturn(Routes routes) {
    this.routes = routes;
  }

  /** 進んでよい場所か。 */
  public boolean isAllowed(@Nullable String next) {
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

  /** 進んでよい場所ならそのまま、ほかは fallback を返す。 */
  public String resolve(@Nullable String next, String fallback) {
    return isAllowed(next) ? next : fallback;
  }

  /** path に、進む先を付ける。進んでよい場所でなければ付けない。 */
  public String append(String path, @Nullable String next) {
    if (!isAllowed(next)) {
      return path;
    }
    var separator = path.contains("?") ? "&" : "?";
    return path + separator + "next=" + URLEncoder.encode(next, StandardCharsets.UTF_8);
  }
}
