package bouquet.privacy.calculation;

import java.util.Optional;

/**
 * 個人情報を消す求めの進み具合と、移れる先（BR47.2、BR47.3）。保存を知らない。
 *
 * <p>移れる先は、確かめ中から行わなかったか実行する、実行するから完了だけ。行わなかったと完了は、終わりの状態。
 */
public enum ErasureProgress {
  /** 確かめ中。得意先を使えなくする前から、確かめ終わるまで。 */
  CHECKING("checking"),
  /** 行わなかった。出荷前の受注があった、または得意先を止められなかった。 */
  DECLINED("declined"),
  /** 実行する。消す取引の前に書く。 */
  EXECUTING("executing"),
  /** 完了。取引の確定の後に書く。 */
  COMPLETED("completed");

  /** 止まった求めを、どこから続けるか。 */
  public enum ResumeAction {
    /** 得意先を使えなくするところから、確かめ直す。 */
    CHECK_AGAIN,
    /** 消す取引から行う。出荷前の確かめはやり直さない。 */
    EXECUTE,
    /** 得意先が使えない状態なら、使える状態に戻す。 */
    RESTORE_CUSTOMER,
    /** 続きはない。 */
    NONE
  }

  private final String wireName;

  ErasureProgress(String wireName) {
    this.wireName = wireName;
  }

  /** 求めの記録に書く名前。 */
  public String wireName() {
    return wireName;
  }

  /** 記録の名前から読み戻す。知らない名前は空。 */
  public static Optional<ErasureProgress> fromWire(String name) {
    for (var progress : values()) {
      if (progress.wireName.equals(name)) {
        return Optional.of(progress);
      }
    }
    return Optional.empty();
  }

  /** 終わりの状態（完了、行わなかった）。 */
  public boolean isFinished() {
    return this == COMPLETED || this == DECLINED;
  }

  /** 次の進み具合へ移れるか。同じ状態への移りは、移りではない。 */
  public boolean canMoveTo(ErasureProgress next) {
    return switch (this) {
      case CHECKING -> next == DECLINED || next == EXECUTING;
      case EXECUTING -> next == COMPLETED;
      case DECLINED, COMPLETED -> false;
    };
  }

  /** 止まった所ごとの続き。 */
  public ResumeAction resumeAction() {
    return switch (this) {
      case CHECKING -> ResumeAction.CHECK_AGAIN;
      case EXECUTING -> ResumeAction.EXECUTE;
      case DECLINED -> ResumeAction.RESTORE_CUSTOMER;
      case COMPLETED -> ResumeAction.NONE;
    };
  }
}
