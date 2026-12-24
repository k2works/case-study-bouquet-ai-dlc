package bouquet.web;

import jakarta.servlet.http.HttpServletRequest;

/** 社内の入口にも得意先の入口にも共通の、失敗の画面の種類。状態の番号と文言だけを持つ。 */
public enum CommonFailure implements FailureKind {
  NOT_FOUND(404, "ページが見つかりません。"),
  WRONG_HOST(400, "この宛先では使えません。http://localhost から始まる場所を開いてください。"),
  UNREADABLE(400, "送られた内容を読み取れませんでした。画面を開き直してから、もう一度お試しください。"),
  TOO_LARGE(413, "送った内容が大きすぎます。1 MB までにしてください。"),
  REJECTED(403, "操作を受け付けられませんでした。何も変わっていません。画面を開き直してから、もう一度お試しください。"),
  LOAD_FAILED(500, "読み込めませんでした。"),
  SAVE_FAILED(500, "保存できませんでした。何も変わっていません。もう一度お試しください。");

  private final int status;
  private final String message;

  CommonFailure(int status, String message) {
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

  /** 仕組みの失敗のうち、見ることの失敗か、変えることの失敗か。 */
  public static CommonFailure ofSystem(HttpServletRequest request) {
    return RequestFacts.isReading(request) ? LOAD_FAILED : SAVE_FAILED;
  }
}
