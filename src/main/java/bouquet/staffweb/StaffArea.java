package bouquet.staffweb;

import bouquet.web.Area;
import bouquet.web.FailureKind;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.ModelAndView;

/** 社内の入口（/shop の外のすべて）。共通の入口のフィルターに、社内の Cookie、写真の受け付け、失敗の画面を渡す。 */
@Component
class StaffArea implements Area {
  private final StaffCookies cookies;
  private final FailureController failures;

  StaffArea(StaffCookies cookies, FailureController failures) {
    this.cookies = cookies;
    this.failures = failures;
  }

  @Override
  public boolean covers(String path) {
    return !(path.equals("/shop") || path.startsWith("/shop/"));
  }

  @Override
  public String actorKey() {
    return "staffId";
  }

  @Override
  public boolean hasSessionCookie(HttpServletRequest request) {
    return cookies.readSession(request).isPresent();
  }

  @Override
  public String loginPath() {
    return StaffGateFilter.LOGIN;
  }

  @Override
  public void requireLogin(HttpServletRequest request, HttpServletResponse response) {
    StaffGateFilter.requireLogin(request, response);
  }

  @Override
  public @Nullable FailureKind checkRequest(HttpServletRequest request) {
    return Uploads.check(request);
  }

  @Override
  public FailureKind tooLarge(HttpServletRequest request) {
    return Uploads.tooLarge(request);
  }

  @Override
  public void send(
      FailureKind kind, HttpServletRequest request, HttpServletResponse response, int status)
      throws IOException {
    Failure.of(kind).send(request, response, status);
  }

  @Override
  public ModelAndView failureScreen(HttpServletRequest request, int status) {
    return failures.show(request);
  }
}
