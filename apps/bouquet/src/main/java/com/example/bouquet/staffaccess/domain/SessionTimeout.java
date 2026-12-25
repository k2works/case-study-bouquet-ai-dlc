package com.example.bouquet.staffaccess.domain;

import java.time.Duration;
import java.time.OffsetDateTime;

/**
 * ログイン中の状態の、30 分で使えなくする判断と、24 時間で片付ける判断（BR34.1、BR34.3、BR34.7）。
 *
 * <p>長さは、ここにだけ書く。時刻は引数で受け、時計を読まない。境目は終わりを含まない。
 */
public final class SessionTimeout {

  /** 最後の操作から、使えなくなるまでの長さ。 */
  public static final Duration TIMEOUT = Duration.ofMinutes(30);

  /** 最後の操作から、片付けの対象になるまでの長さ。 */
  public static final Duration STALE_AFTER = Duration.ofHours(24);

  private SessionTimeout() {}

  /** 終わる時刻。最後の操作 + 30 分。 */
  public static OffsetDateTime expiresAt(OffsetDateTime lastOperatedAt) {
    return lastOperatedAt.plus(TIMEOUT);
  }

  /** もう使えないか。now が終わる時刻以上なら使えない。 */
  public static boolean isExpired(OffsetDateTime lastOperatedAt, OffsetDateTime now) {
    return !now.isBefore(expiresAt(lastOperatedAt));
  }

  /** 終わる時刻までの長さ。使えないときは 0。 */
  public static Duration remaining(OffsetDateTime lastOperatedAt, OffsetDateTime now) {
    Duration left = Duration.between(now, expiresAt(lastOperatedAt));
    return left.isNegative() ? Duration.ZERO : left;
  }

  /** 片付けの対象か。最後の操作から 24 時間ちょうどで対象になる。 */
  public static boolean isStale(OffsetDateTime lastOperatedAt, OffsetDateTime now) {
    return !lastOperatedAt.isAfter(staleBefore(now));
  }

  /** この時刻以前に最後の操作をした状態は、片付けの対象。 */
  public static OffsetDateTime staleBefore(OffsetDateTime now) {
    return now.minus(STALE_AFTER);
  }
}
