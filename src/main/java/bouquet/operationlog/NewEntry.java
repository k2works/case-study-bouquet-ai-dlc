package bouquet.operationlog;

import org.jspecify.annotations.Nullable;

/**
 * 足す操作の記録（K3 の appendEntry）。
 *
 * @param operationKind 操作の種類。作る部品が名前を決める
 * @param orderNumber 受注に関わる記録では必ず入れる
 * @param customerId 得意先に関わる記録では必ず入れる
 * @param content 操作の内容。個人情報、連絡先の値、パスワードを入れない
 * @param personalContent 個人情報はここだけに入れる
 */
public record NewEntry(
    String operationKind,
    String targetKind,
    String targetId,
    @Nullable String orderNumber,
    @Nullable String customerId,
    String content,
    @Nullable String personalContent) {

  /** 受注にも得意先にも関わらず、個人情報もない記録。 */
  public static NewEntry of(
      String operationKind, String targetKind, String targetId, String content) {
    return new NewEntry(operationKind, targetKind, targetId, null, null, content, null);
  }
}
