package com.bouquet.shared;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * ログに残す 5 種類（呼び出し、断り、変更、故障、注意）の行を書きます。残す項目はここにあるものだけです（observability-design.md）。
 *
 * <p>入力された値、アドレスの値、例外の文章は残しません。日時と問い合わせ番号は、ログの設定が付けます。
 */
public final class EventLog {

  private static final Logger LOG = LoggerFactory.getLogger(EventLog.class);

  private EventLog() {}

  /**
   * 1 回の呼び出しが終わったことを残します。
   *
   * @param addressPattern アドレスの型。値は入れない
   */
  public static void request(String method, String addressPattern, int status, long millis) {
    LOG.info(
        "kind=request method={} address={} status={} millis={}",
        method,
        addressPattern,
        status,
        millis);
  }

  /** 業務の部品が断ったことを、理由の名前だけで残します。 */
  public static void refusal(String operation, Result.Refused<?> refused) {
    String fields =
        refused.errors().stream()
            .map(error -> error.field() + ":" + error.reason())
            .collect(Collectors.joining(",", "[", "]"));
    LOG.info("kind=refusal operation={} reason={} fields={}", operation, refused.reason(), fields);
  }

  /**
   * 商品を変えたことを残します（NFR10.9）。
   *
   * @param target 変えたものの種類と番号。名前や値は入れない
   * @param staffId 変えたスタッフの番号。氏名は入れない
   */
  public static void change(String operation, String target, long staffId) {
    LOG.info("kind=change operation={} target={} staff={}", operation, target, staffId);
  }

  /**
   * 花束を変えたことを、変えた後の販売状態も付けて残します（NFR10.9）。
   *
   * @param saleStatus 変えた後の販売状態の名前
   */
  public static void change(String operation, String target, long staffId, Enum<?> saleStatus) {
    LOG.info(
        "kind=change operation={} target={} staff={} saleStatus={}",
        operation,
        target,
        staffId,
        saleStatus.name());
  }

  /**
   * 受注ができたことを残します（NFR10.13）。氏名、住所、電話番号、メッセージ、確定用の番号は、渡せません。
   *
   * @param channel 受付方法の名前
   * @param operatorKind 注文した人の種類（WEB なら得意先、電話ならスタッフ）
   * @param operatorId 注文した人の番号
   */
  public static void orderPlaced(
      long orderNumber, Enum<?> channel, OperatorKind operatorKind, long operatorId) {
    LOG.info(
        "kind=change operation=ordering.order.placed target=order:{} channel={} operator={}:{}",
        orderNumber,
        channel.name(),
        operatorKind,
        operatorId);
  }

  /** 受注を取り消したことを、スタッフの番号だけで残します（NFR10.14）。 */
  public static void orderCancelled(long orderNumber, long staffId) {
    LOG.info(
        "kind=change operation=ordering.order.cancelled target=order:{} staff={}",
        orderNumber,
        staffId);
  }

  /** 同じ確定用の番号の 2 回目以降が、最初の注文番号を返したことを残します（NFR10.15）。 */
  public static void orderReplayed(long orderNumber) {
    LOG.info("kind=change operation=ordering.order.replayed target=order:{}", orderNumber);
  }

  /** 電話注文の 2 回目以降を、受付方法を付けて残します（NFR10.30）。WEB の行は、受付方法を付けない形のままです。 */
  public static void orderReplayed(long orderNumber, Enum<?> channel) {
    LOG.info(
        "kind=change operation=ordering.order.replayed target=order:{} channel={}",
        orderNumber,
        channel.name());
  }

  /** 古い確定用の番号を消したことを、件数だけで残します。0 件のときは呼びません（NFR10.15）。 */
  public static void submissionsPurged(int count) {
    LOG.info("kind=change operation=ordering.submission.purged count={}", count);
  }

  /** 選べる届け日がない花束を断ったことを、花束の番号だけで残します（NFR10.17）。 */
  public static void emptyWindow(long bouquetId) {
    LOG.info("kind=notice type=EMPTY_WINDOW reason=TOO_EARLY bouquet={}", bouquetId);
  }

  /**
   * 在庫と入荷予定を保存したことを残します（NFR10.19）。スタッフの氏名と単品の名前は、渡せません。
   *
   * @param lots 保存した在庫の行の数
   * @param totalQuantity 在庫の数量の合計
   * @param added 追加した入荷予定の件数
   * @param changed 修正した入荷予定の件数
   * @param deleted 削除した入荷予定の件数
   */
  public static void stockSaved(
      long itemId,
      LocalDate countedOn,
      int lots,
      long totalQuantity,
      int added,
      int changed,
      int deleted,
      long staffId) {
    LOG.info(
        "kind=change operation=inventory.stock.saved target=item:{} countedOn={} lots={}"
            + " quantity={} arrivalsAdded={} arrivalsChanged={} arrivalsDeleted={} staff={}",
        itemId,
        countedOn,
        lots,
        totalQuantity,
        added,
        changed,
        deleted,
        staffId);
  }

  /** ほかの人が先に更新していたため、保存を断ったことを残します（NFR10.20）。入力の値と更新した人の氏名は、渡せません。 */
  public static void stockConflicted(long itemId, long staffId) {
    LOG.info(
        "kind=change operation=inventory.stock.conflicted target=item:{} staff={}",
        itemId,
        staffId);
  }

  /** 想定外の故障を、種類と起きた場所だけで残します。 */
  public static void fault(String operation, Throwable failure) {
    LOG.error(
        "kind=fault operation={} type={} at={} sqlState={}",
        operation,
        failure.getClass().getSimpleName(),
        placeOf(failure),
        sqlStateOf(failure));
  }

  /** 続けた失敗でログインを止めたことを、得意先かスタッフかだけで残します（NFR10.6）。 */
  public static void loginLocked(OperatorKind kind) {
    LOG.warn("kind=notice type=LOGIN_LOCKED account={}", kind);
  }

  /** 停止されたスタッフを断ったことを、誰かが分からない形で残します（NFR10.7）。 */
  public static void staffInactive() {
    LOG.info("kind=notice type=STAFF_INACTIVE");
  }

  /** 古い記録の掃除に失敗したことを、種類と起きた場所だけで残します（NFR10.8）。 */
  public static void cleanupFailed(Throwable failure) {
    LOG.warn(
        "kind=notice type=CLEANUP_FAILED failure={} at={} sqlState={}",
        failure.getClass().getSimpleName(),
        placeOf(failure),
        sqlStateOf(failure));
  }

  /** このプログラムの中で、故障に最も近い行です。なければ、故障が起きた行です。 */
  private static String placeOf(Throwable failure) {
    StackTraceElement[] frames = failure.getStackTrace();
    return Arrays.stream(frames)
        .filter(frame -> frame.getClassName().startsWith("com.bouquet."))
        .findFirst()
        .or(() -> Arrays.stream(frames).findFirst())
        .map(frame ->
            "%s.%s:%d"
                .formatted(frame.getClassName(), frame.getMethodName(), frame.getLineNumber()))
        .orElse("-");
  }

  private static String sqlStateOf(Throwable failure) {
    for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
      if (cause instanceof SQLException sql && sql.getSQLState() != null) {
        return sql.getSQLState();
      }
    }
    return "-";
  }
}
