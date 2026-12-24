package bouquet.accounts.calculation;

import java.time.Duration;
import java.time.Instant;

/**
 * ログインの失敗の数えと締め出しの移り変わり（BR29.4、NFR5.9）。保存を知らない。
 *
 * <p>失敗が 5 回に達したら 15 分の間、締め出す。締め出しの期限と同じ時刻からは使える。成功すると 0 回に戻す。
 */
public final class LoginAttemptRules {
  /** 締め出しに至る失敗の回数。 */
  public static final int MAX_FAILURES = 5;

  /** 締め出す時間。 */
  public static final Duration LOCK_TIME = Duration.ofMinutes(15);

  private LoginAttemptRules() {}

  /**
   * 数えの状態。
   *
   * @param attempts 失敗の回数
   * @param lockedUntil 締め出しの期限。締め出していなければ null
   */
  public record State(int attempts, Instant lockedUntil) {
    public static final State CLEAN = new State(0, null);
  }

  /** この時刻に締め出されているか。期限と同じ時刻からは、締め出されていない。 */
  public static boolean isLocked(State state, Instant now) {
    return state.lockedUntil() != null && now.isBefore(state.lockedUntil());
  }

  /** 失敗の次の状態。締め出しの間は変えない。期限が過ぎていれば、0 回から数え直す。 */
  public static State afterFailure(State state, Instant now) {
    if (isLocked(state, now)) {
      return state;
    }
    var attempts = (state.lockedUntil() == null ? state.attempts() : 0) + 1;
    return attempts >= MAX_FAILURES
        ? new State(MAX_FAILURES, now.plus(LOCK_TIME))
        : new State(attempts, null);
  }

  /** 成功の次の状態。 */
  public static State afterSuccess() {
    return State.CLEAN;
  }
}
