package com.example.bouquet.staffaccess.domain;

import java.time.Duration;
import java.time.OffsetDateTime;

/**
 * 1 つのログイン名の、続けて断ったログインの数（BR33.2 から BR33.5）。書き換えない値で、数えるたびに新しい値を作る（SC17）。
 *
 * <p>止める長さと回数は、ここにだけ書く。時刻は引数で受け、時計を読まない。
 *
 * @param count 続けて断った数。1 から 5
 * @param lastFailedAt 最後に数えた失敗の時刻
 */
public record LoginFailure(int count, OffsetDateTime lastFailedAt) {

  /** 止め始める数。数はこれより増やさない（BR33.2）。 */
  public static final int LIMIT = 5;

  /** 止める長さ。最後の失敗から、この長さで 0 に戻る（BR33.3、BR33.5）。 */
  public static final Duration SUSPENSION = Duration.ofMinutes(15);

  /** 1 回目の失敗。 */
  public static LoginFailure first(OffsetDateTime now) {
    return new LoginFailure(1, now);
  }

  /** 1 回数えた値。最後の失敗の時刻は、今の値と now の遅いほうにし、戻さない（BR33.2）。 */
  public LoginFailure next(OffsetDateTime now) {
    OffsetDateTime latest = now.isAfter(lastFailedAt) ? now : lastFailedAt;
    return new LoginFailure(Math.min(count + 1, LIMIT), latest);
  }

  /** 止めているか。数が 5 で、now が最後の失敗 + 15 分より前。下の境目は置かない（BR33.3）。 */
  public boolean suspends(OffsetDateTime now) {
    return reachedLimit() && !expired(now);
  }

  /** 最後の失敗から 15 分たち、なかったものとして扱えるか。終わりを含まない（BR33.5）。 */
  public boolean expired(OffsetDateTime now) {
    return !now.isBefore(lastFailedAt.plus(SUSPENSION));
  }

  /** 止め始める数に届いたか。 */
  public boolean reachedLimit() {
    return count >= LIMIT;
  }
}
