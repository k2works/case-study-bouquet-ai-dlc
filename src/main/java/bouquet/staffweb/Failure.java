package bouquet.staffweb;

import bouquet.web.CommonFailure;
import bouquet.web.FailureKind;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.jspecify.annotations.Nullable;

/**
 * 社内の失敗の画面の種類。中身のエラーは示さない。
 *
 * <p>状態の番号と文言が共通のものは {@link CommonFailure} から取り、社内の入口だけのものをここに持つ。
 */
enum Failure implements FailureKind {
  NOT_FOUND(CommonFailure.NOT_FOUND),
  ITEM_NOT_FOUND(404, "単品が見つかりません。"),
  PRODUCT_NOT_FOUND(404, "商品が見つかりません。"),
  SUPPLIER_NOT_FOUND(404, "仕入先が見つかりません。"),
  LOT_NOT_FOUND(404, "入荷分が見つかりません。"),
  PURCHASE_NOT_FOUND(404, "発注が見つかりません。"),
  STAFF_NOT_FOUND(404, "担当者が見つかりません。"),
  ORDER_NOT_FOUND(404, "受注が見つかりません。"),
  CUSTOMER_NOT_FOUND(404, "得意先が見つかりません。"),
  ADMIN_ONLY(403, "この画面は管理者だけが使えます。"),
  WRONG_HOST(CommonFailure.WRONG_HOST),
  UNREADABLE(CommonFailure.UNREADABLE),
  TOO_LARGE(CommonFailure.TOO_LARGE),
  PHOTO_TOO_LARGE(413, "写真は 5MBまでです。前の画面に戻って、写真を選び直してください。"),
  REJECTED(CommonFailure.REJECTED),
  SUSPENDED(503, "ただいま休止しています。管理者に連絡してください。"),
  LOAD_FAILED(CommonFailure.LOAD_FAILED),
  SAVE_FAILED(CommonFailure.SAVE_FAILED);

  private static final String ATTRIBUTE = Failure.class.getName();

  private final int status;
  private final String message;

  Failure(FailureKind common) {
    this(common.status(), common.message());
  }

  Failure(int status, String message) {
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

  /** 共通の種類を、社内の画面にする。社内の種類は、そのまま返す。 */
  static Failure of(FailureKind kind) {
    return kind instanceof Failure staff ? staff : valueOf(kind.name());
  }

  /** この失敗の画面を返す。 */
  void send(HttpServletRequest request, HttpServletResponse response) throws IOException {
    send(request, response, status);
  }

  void send(HttpServletRequest request, HttpServletResponse response, int status)
      throws IOException {
    request.setAttribute(ATTRIBUTE, this);
    response.sendError(status);
  }

  /** 送られた失敗。仕組みの部品が番号だけを返したときは null。 */
  static @Nullable Failure sentIn(HttpServletRequest request) {
    return (Failure) request.getAttribute(ATTRIBUTE);
  }

  /** 仕組みの失敗のうち、見ることの失敗か、変えることの失敗か。 */
  static Failure ofSystem(HttpServletRequest request) {
    return RequestFacts.isReading(request) ? LOAD_FAILED : SAVE_FAILED;
  }
}
