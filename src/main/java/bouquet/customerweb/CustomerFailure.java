package bouquet.customerweb;

import bouquet.web.CommonFailure;
import bouquet.web.FailureKind;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.jspecify.annotations.Nullable;

/** 得意先の失敗の画面の種類。中身のエラーは示さない。共通のものは {@link CommonFailure} から取る。 */
enum CustomerFailure implements FailureKind {
  NOT_FOUND(CommonFailure.NOT_FOUND),
  PRODUCT_NOT_FOUND(404, "この花束は、現在お受けしていません。"),
  ORDER_NOT_FOUND(404, "ご注文が見つかりません。"),
  WRONG_HOST(CommonFailure.WRONG_HOST),
  UNREADABLE(CommonFailure.UNREADABLE),
  TOO_LARGE(CommonFailure.TOO_LARGE),
  REJECTED(CommonFailure.REJECTED),
  SUSPENDED(503, "ただいま休止しています。しばらくしてからお試しください。"),
  LOAD_FAILED(CommonFailure.LOAD_FAILED),
  SAVE_FAILED(CommonFailure.SAVE_FAILED);

  private static final String ATTRIBUTE = CustomerFailure.class.getName();

  private final int status;
  private final String message;

  CustomerFailure(FailureKind common) {
    this(common.status(), common.message());
  }

  CustomerFailure(int status, String message) {
    this.status = status;
    this.message = message;
  }

  @Override
  public int status() {
    return status;
  }

  @Override
  public String message() {
    return message;
  }

  static CustomerFailure of(FailureKind kind) {
    return kind instanceof CustomerFailure own ? own : valueOf(kind.name());
  }

  void send(HttpServletRequest request, HttpServletResponse response, int status)
      throws IOException {
    request.setAttribute(ATTRIBUTE, this);
    response.sendError(status);
  }

  static @Nullable CustomerFailure sentIn(HttpServletRequest request) {
    return (CustomerFailure) request.getAttribute(ATTRIBUTE);
  }
}
