package bouquet.web;

import bouquet.shared.ServiceFlag;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 休止の間、すべての入口を断る、1 か所の関門（BR48.1）。Spring Security の前に置く（順序 -200）。
 *
 * <p>判定は、記憶の中の旗を 1 回読むだけで、保存場所に問い合わせない。通すのは、動いているかの確かめ（live、ready）と見た目のファイルだけ。 存在しない経路も、休止の間は 503
 * で断る。
 */
public class ServiceStateFilter extends OncePerRequestFilter {
  /** この順序で、守りのヘッダーを付ける入口の後ろ、Spring Security の前に入る。 */
  public static final int ORDER = -200;

  private final ServiceFlag flag;

  public ServiceStateFilter(ServiceFlag flag) {
    this.flag = flag;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    if (flag.isSuspended() && !isStillOpen(request.getRequestURI())) {
      SuspendedPage.write(request, response);
      return;
    }
    chain.doFilter(request, response);
  }

  private static boolean isStillOpen(String path) {
    return path.equals(Paths.LIVE) || path.equals(Paths.READY) || path.startsWith(Paths.ASSETS);
  }
}
