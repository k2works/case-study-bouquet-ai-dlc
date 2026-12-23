package bouquet.staffweb;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.jspecify.annotations.Nullable;

/** 失敗の画面の種類。中身のエラーは示さない。 */
enum Failure {
  NOT_FOUND(404, "ページが見つかりません。"),
  ITEM_NOT_FOUND(404, "単品が見つかりません。"),
  PRODUCT_NOT_FOUND(404, "商品が見つかりません。"),
  SUPPLIER_NOT_FOUND(404, "仕入先が見つかりません。"),
  LOT_NOT_FOUND(404, "入荷分が見つかりません。"),
  PURCHASE_NOT_FOUND(404, "発注が見つかりません。"),
  STAFF_NOT_FOUND(404, "担当者が見つかりません。"),
  ADMIN_ONLY(403, "この画面は管理者だけが使えます。"),
  WRONG_HOST(400, "この宛先では使えません。http://localhost から始まる場所を開いてください。"),
  UNREADABLE(400, "送られた内容を読み取れませんでした。画面を開き直してから、もう一度お試しください。"),
  TOO_LARGE(413, "送った内容が大きすぎます。1 MB までにしてください。"),
  PHOTO_TOO_LARGE(413, "写真は 5MBまでです。前の画面に戻って、写真を選び直してください。"),
  REJECTED(403, "操作を受け付けられませんでした。何も変わっていません。画面を開き直してから、もう一度お試しください。"),
  SUSPENDED(503, "ただいま休止しています。管理者に連絡してください。"),
  LOAD_FAILED(500, "読み込めませんでした。"),
  SAVE_FAILED(500, "保存できませんでした。何も変わっていません。もう一度お試しください。");

  private static final String ATTRIBUTE = Failure.class.getName();

  private final int status;
  private final String message;

  Failure(int status, String message) {
    this.status = status;
    this.message = message;
  }

  String message() {
    return message;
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
