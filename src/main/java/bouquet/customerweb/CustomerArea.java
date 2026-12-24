package bouquet.customerweb;

import bouquet.web.Area;
import bouquet.web.CommonFailure;
import bouquet.web.EntryFilter;
import bouquet.web.FailureKind;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.ModelAndView;

/** 得意先の入口（/shop の下）。共通の入口のフィルターに、得意先の Cookie、受け付ける本体の大きさ、失敗の画面を渡す。写真の受け付けはない。 */
@Component
class CustomerArea implements Area {
  private static final long MAX_BYTES = 1024L * 1024L;

  private final CustomerCookies cookies;
  private final CustomerFailureController failures;

  CustomerArea(CustomerCookies cookies, CustomerFailureController failures) {
    this.cookies = cookies;
    this.failures = failures;
  }

  @Override
  public boolean covers(String path) {
    return path.equals(CustomerPaths.ROOT) || path.startsWith(CustomerPaths.ROOT + "/");
  }

  @Override
  public String actorKey() {
    return "customerId";
  }

  @Override
  public boolean hasSessionCookie(HttpServletRequest request) {
    return cookies.readSession(request).isPresent();
  }

  @Override
  public String loginPath() {
    return CustomerPaths.LOGIN;
  }

  @Override
  public void requireLogin(HttpServletRequest request, HttpServletResponse response) {
    CustomerGateFilter.requireLogin(request, response);
  }

  @Override
  public @Nullable FailureKind checkRequest(HttpServletRequest request) {
    if (EntryFilter.isMultipart(request)) {
      return CommonFailure.UNREADABLE;
    }
    return request.getContentLengthLong() > MAX_BYTES ? CommonFailure.TOO_LARGE : null;
  }

  @Override
  public FailureKind tooLarge(HttpServletRequest request) {
    return CommonFailure.TOO_LARGE;
  }

  @Override
  public void send(
      FailureKind kind, HttpServletRequest request, HttpServletResponse response, int status)
      throws IOException {
    CustomerFailure.of(kind).send(request, response, status);
  }

  @Override
  public ModelAndView failureScreen(HttpServletRequest request, int status) {
    return failures.show(request);
  }
}
