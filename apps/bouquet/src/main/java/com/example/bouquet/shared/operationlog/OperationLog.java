package com.example.bouquet.shared.operationlog;

import java.security.SecureRandom;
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
    logger.info("op={} kind=done material={}", operation, materialId);
  }

  /** 届いた花材の予定を消した。在庫に足したかも書く。本数と日付は書かない（NFR11.8）。 */
  public void received(String operation, String materialId, boolean added) {
    logger.info(
        "op={} kind=done material={} stock={}",
        operation,
        materialId,
        added ? "added" : "unchanged");
  }

  /** ほかの人が先に変えていたので、花材についての操作を断った（OD4）。 */
  public void conflict(String operation, String materialId) {
    logger.info("op={} kind=conflict material={}", operation, materialId);
  }

  /** 受注についての操作が終わった。受注番号だけを書き、注文の内容は書かない（BR9.2）。 */
  public void doneForOrder(String operation, String orderNumber) {
    logger.info("op={} kind=done order={}", operation, orderNumber);
  }

  /** 決まった形に合わない値が届いた。欄の名前だけを書き、値は書かない。 */
  public void malformed(String operation, List<String> fields) {
    logger.warn("op={} kind=malformed fields={}", operation, String.join(",", fields));
  }

  /** ログインを断った。ログイン名は書かない。 */
  public void rejectedLogin(String operation) {
    logger.warn("op={} kind=rejectedLogin", operation);
  }

  /** 中身を見る前に、届いたものを断った。 */
  public void refusedRequest(Reason reason) {
    logger.warn("kind=refusedRequest reason={}", reason.label);
  }

  /** 操作が故障で終わった。例外の文は書かず、型、状態の番号、起きた場所だけを書く。 */
  public void fault(String operation, Throwable fault) {
    logger.error("op={} kind=fault {}", operation, FaultTrail.of(fault));
  }

  /** 届いたものを断った理由の種類。 */
  public enum Reason {
    /** 操作の確かめの値が合わない。 */
    CSRF_MISMATCH("csrfMismatch"),
    /** 量が多いか、長さが示されていない。 */
    TOO_LARGE("tooLarge"),
    /** アドレスや送り方の形が正しくない。 */
    MALFORMED_ADDRESS("malformedAddress");

    private final String label;

    Reason(String label) {
      this.label = label;
    }
  }
}
