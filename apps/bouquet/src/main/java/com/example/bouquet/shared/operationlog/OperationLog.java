package com.example.bouquet.shared.operationlog;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

/**
 * 動作の記録（OD1、OD2）。記録の道具を直接使うのは、このまとまりだけにする。
 *
 * <p>例外の文、届いた値、個人情報は、どれも受け取らないか、書かない。
 */
public final class OperationLog {

  /** 自分で書く記録の名前。ほかの記録は、値を含むかもしれないので文を書かない。 */
  static final String LOGGER_NAME = "bouquet";

  private static final String ID = "id";
  private static final int ID_LENGTH = 8;
  private static final String ID_LETTERS = "0123456789abcdefghijklmnopqrstuvwxyz";

  private final Logger logger = LoggerFactory.getLogger(LOGGER_NAME);
  private final SecureRandom random = new SecureRandom();

  /** 操作を始める。これから書く行に付ける番号を、乱数で作って返す。 */
  public String begin() {
    StringBuilder id = new StringBuilder();
    for (int i = 0; i < ID_LENGTH; i++) {
      id.append(ID_LETTERS.charAt(random.nextInt(ID_LETTERS.length())));
    }
    resume(id.toString());
    return id.toString();
  }

  /** 前に始めた操作の続きとして書く。 */
  public void resume(String id) {
    MDC.put(ID, id);
  }

  /** 今の操作の番号。画面に「問い合わせの番号」として示す。 */
  public String currentId() {
    return MDC.get(ID);
  }

  /** 操作を終える。 */
  public void end() {
    MDC.remove(ID);
  }

  /** アプリが受け付けを始めた。 */
  public void started(String version, String file, String port) {
    logger.info("kind=started version={} port={} file={}", version, port, file);
  }

  /** アプリが止まる。 */
  public void stopped(String version) {
    logger.info("kind=stopped version={}", version);
  }

  /** 操作が終わった。 */
  public void done(String operation) {
    logger.info("op={} kind=done", operation);
  }

  /** 花材についての操作が終わった。 */
  public void done(String operation, String materialId) {
    logger.info("op={} kind=done material={}", operation, LogValues.materialId(materialId));
  }

  /** 届いた花材の予定を消した。在庫に足したかも書く。本数と日付は書かない（NFR11.8）。 */
  public void received(String operation, String materialId, boolean added) {
    logger.info(
        "op={} kind=done material={} stock={}",
        operation,
        LogValues.materialId(materialId),
        added ? "added" : "unchanged");
  }

  /** ほかの人が先に変えていたので、花材についての操作を断った（OD4）。 */
  public void conflict(String operation, String materialId) {
    logger.info("op={} kind=conflict material={}", operation, LogValues.materialId(materialId));
  }

  /** ほかの人が先に変えていたので、花束の変更を断った（OD6、NFR11.15）。花束の番号だけを書く。 */
  public void conflictForBouquet(String operation, String bouquetId) {
    logger.info("op={} kind=conflict bouquet={}", operation, LogValues.bouquetId(bouquetId));
  }

  /**
   * 受注についての操作が終わった。受注番号と、送り直しの印、違ったことの印だけを書き、注文の内容は書かない（BR9.2、OD11）。印は、付くときだけ書く。受注の経路を、行の最後に書く（BR42.1、OD17）。
   */
  public void doneForOrder(
      String operation,
      String orderNumber,
      boolean resent,
      boolean differsFromAccepted,
      String channel) {
    logger.info(
        "op={} kind=done order={}{}{} channel={}",
        operation,
        orderNumber,
        resent ? " resent=true" : "",
        differsFromAccepted ? " differs=true" : "",
        LogValues.channel(channel));
  }

  /** 確定を断った（OD9、NFR11.19）。花束の番号は、決まった形に合うときだけ書く（SD28）。受注の経路を、行の最後に書く（BR42.1、OD17）。 */
  public void refusedForBouquet(
      String operation, Refusal refusal, String bouquetId, String channel) {
    logger.info(
        "op={} kind=refused reason={} bouquet={} channel={}",
        operation,
        refusal.label,
        LogValues.bouquetId(bouquetId),
        LogValues.channel(channel));
  }

  /** 受注ができるまでに時間がかかった（OD10、NFR11.20）。受注の経路を、行の最後に書く（OD17）。 */
  public void slowForOrder(String operation, Duration elapsed, String orderNumber, String channel) {
    logger.warn(
        "op={} kind=slow elapsedMillis={} result=placed order={} channel={}",
        operation,
        elapsed.toMillis(),
        orderNumber,
        LogValues.channel(channel));
  }

  /** 受注を作らずに終わるまでに、時間がかかった（OD10、NFR11.20）。受注の経路を、行の最後に書く（OD17）。 */
  public void slow(String operation, Duration elapsed, Outcome outcome, String channel) {
    logger.warn(
        "op={} kind=slow elapsedMillis={} result={} channel={}",
        operation,
        elapsed.toMillis(),
        outcome.label,
        LogValues.channel(channel));
  }

  /** 花束についての操作が終わった。花束の番号と写真の有無だけを書き、名前、説明、ファイルの名前は書かない（OD6、SD21）。 */
  public void doneForBouquet(String operation, String bouquetId, boolean hasPhoto) {
    logger.info(
        "op={} kind=done bouquet={} photo={}",
        operation,
        LogValues.bouquetId(bouquetId),
        hasPhoto ? "yes" : "no");
  }

  /** 混み合っていて断った（OD7）。 */
  public void busy(String operation, Reason reason) {
    logger.warn("op={} kind=refused reason={}", operation, reason.label);
  }

  /** 花束の行を待ちきれずに断った（OD7）。花束の番号だけを添える。 */
  public void busyForBouquet(String operation, Reason reason, String bouquetId) {
    logger.warn(
        "op={} kind=refused reason={} bouquet={}",
        operation,
        reason.label,
        LogValues.bouquetId(bouquetId));
  }

  /** 決まった形に合わない値が届いた。欄の名前だけを書き、値は書かない。 */
  public void malformed(String operation, List<String> fields) {
    logger.warn("op={} kind=malformed fields={}", operation, String.join(",", fields));
  }

  /** 確定の操作に、決まった形に合わない値が届いた。欄の名前と受注の経路だけを書き、値は書かない（BR42.1、OD17）。 */
  public void malformed(String operation, List<String> fields, String channel) {
    logger.warn(
        "op={} kind=malformed fields={} channel={}",
        operation,
        String.join(",", fields),
        LogValues.channel(channel));
  }

  /** ログインを断った。ログイン名は書かない。 */
  public void rejectedLogin(String operation) {
    logger.warn("op={} kind=rejectedLogin", operation);
  }

  /** 止めている名前へのログインの試み（OD14）。名前を受け取らない。 */
  public void suspendedLogin() {
    logger.warn("op=login kind=suspended");
  }

  /** 5 回目の失敗で、その名前を止め始めた（OD14）。名前を受け取らない。 */
  public void suspensionStarted() {
    logger.warn("op=login kind=suspendedStarted");
  }

  /** 失敗の数の入れ物が上限に届いた（OD14、SC17）。名前を受け取らない。 */
  public void failuresFull() {
    logger.warn("op=login kind=failuresFull");
  }

  /** 入り口の確かめで、30 分の時間切れのログイン中の状態を終わらせた（OD14）。印を受け取らない。 */
  public void sessionExpired() {
    logger.info("op=checkSession kind=expired");
  }

  /** 延ばさない確かめで、30 分の時間切れのログイン中の状態を終わらせた（OD14）。印を受け取らない。 */
  public void expiryEnded() {
    logger.info("op=checkExpiry kind=ended");
  }

  /** 管理用のコマンドが、故障ではない理由で何も変えずに終わった（OD14）。名前を受け取らない。 */
  public void commandRefused(String operation, CommandRefusal refusal) {
    logger.info("op={} kind={}", operation, refusal.label);
  }

  /** 中身を見る前に、届いたものを断った。 */
  public void refusedRequest(Reason reason) {
    logger.warn("kind=refusedRequest reason={}", reason.label);
  }

  /** 操作が故障で終わった。例外の文は書かず、型、状態の番号、起きた場所だけを書く。 */
  public void fault(String operation, Throwable fault) {
    logger.error("op={} kind=fault {}", operation, FaultTrail.of(fault));
  }

  /** 確定の操作が故障で終わった。故障の跡のあとに、受注の経路を書く（BR42.1、OD17）。 */
  public void fault(String operation, Throwable fault, String channel) {
    logger.error(
        "op={} kind=fault {} channel={}",
        operation,
        FaultTrail.of(fault),
        LogValues.channel(channel));
  }

  /** 受注を取り消した（OD20）。受注番号だけを書く。 */
  public void doneForCancel(String operation, String orderNumber) {
    logger.info("op={} kind=done order={}", operation, LogValues.orderNumber(orderNumber));
  }

  /** 受注の取り消しを断った（OD20）。理由と受注番号だけを書く。 */
  public void refusedForOrder(String operation, CancelResult reason, String orderNumber) {
    logger.info(
        "op={} kind=refused reason={} order={}",
        operation,
        reason.label,
        LogValues.orderNumber(orderNumber));
  }

  /** 受注の取り消しに時間がかかった（OD22）。 */
  public void slowForCancel(
      String operation, Duration elapsed, CancelResult result, String orderNumber) {
    logger.warn(
        "op={} kind=slow elapsedMillis={} result={} order={}",
        operation,
        elapsed.toMillis(),
        result.label,
        LogValues.orderNumber(orderNumber));
  }

  /** 取り消しの結果の種類（OD20、OD22）。 */
  public enum CancelResult {
    /** 取り消した。 */
    CANCELLED("cancelled"),
    /** すでに取り消されていた。 */
    ALREADY_CANCELLED("alreadyCancelled"),
    /** 出荷日の前日を過ぎていた。 */
    TOO_LATE("tooLate"),
    /** 受注が見つからないか、受注番号を読めない。 */
    NOT_FOUND("notFound"),
    /** 故障した。 */
    FAULT("fault");

    private final String label;

    CancelResult(String label) {
      this.label = label;
    }

    /** 記録に書く名前。 */
    public String label() {
      return label;
    }
  }

  /** 管理用のコマンドが何も変えなかった理由（OD14）。 */
  public enum CommandRefusal {
    /** 同じログイン名のスタッフがすでにいる。 */
    ALREADY_EXISTS("alreadyExists"),
    /** その名前のスタッフがいない。 */
    NOT_FOUND("notFound"),
    /** 入力に誤りがある。 */
    INVALID_INPUT("invalidInput");

    private final String label;

    CommandRefusal(String label) {
      this.label = label;
    }
  }

  /** 確定を断った種類（OD9）。invalidInput は記録しない。 */
  public enum Refusal {
    /** 確認している間に、花束の価格か構成が変わった。 */
    QUOTE_CHANGED("quoteChanged"),
    /** 花束が「出さない」か、ない。 */
    NOT_ORDERABLE("notOrderable"),
    /** 届け日が、選べる範囲の外になった。 */
    DELIVERY_DATE_OUT_OF_RANGE("deliveryDateOutOfRange");

    private final String label;

    Refusal(String label) {
      this.label = label;
    }
  }

  /** 受注ができなかった確定の、結果の種類（OD10）。 */
  public enum Outcome {
    /** 入力の値が決まりに合わない。 */
    INVALID_INPUT("invalidInput"),
    /** 届け日が、選べる範囲の外になった。 */
    DELIVERY_DATE_OUT_OF_RANGE("deliveryDateOutOfRange"),
    /** 花束が「出さない」か、ない。 */
    NOT_ORDERABLE("notOrderable"),
    /** 花束の価格か構成が変わった。 */
    QUOTE_CHANGED("quoteChanged"),
    /** 故障した。 */
    FAULT("fault");

    private final String label;

    Outcome(String label) {
      this.label = label;
    }

    /** 記録に書く名前。 */
    public String label() {
      return label;
    }
  }

  /** 届いたものを断った理由の種類。 */
  public enum Reason {
    /** 操作の確かめの値が合わない。 */
    CSRF_MISMATCH("csrfMismatch"),
    /** 量が多いか、長さが示されていない。 */
    TOO_LARGE("tooLarge"),
    /** アドレスや送り方の形が正しくない。 */
    MALFORMED_ADDRESS("malformedAddress"),
    /** 写真を読み解く席が空かなかった（SC7）。 */
    PHOTO_BUSY("photoBusy"),
    /** 行を押さえるのを待ちきれなかった（RD23）。 */
    ROW_BUSY("rowBusy");

    private final String label;

    Reason(String label) {
      this.label = label;
    }
  }
}
