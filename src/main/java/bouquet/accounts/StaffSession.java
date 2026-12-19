package bouquet.accounts;

import java.time.Duration;
import java.time.Instant;

/** 担当者のログイン。 */
record StaffSession(StaffMember staff, Instant lastUsedAt) {
  /** 操作がないまま使える時間（NFR5.1）。 */
  static final Duration IDLE_LIMIT = Duration.ofHours(8);

  /** 操作がないまま、期限を過ぎたか。ちょうどの時刻は、過ぎたとみなす。 */
  boolean isIdleExpired(Instant now) {
    return !now.isBefore(lastUsedAt.plus(IDLE_LIMIT));
  }

  /** このまま操作がなければ、ログインが終わる時刻。 */
  Instant endsAt() {
    var idleEnd = lastUsedAt.plus(IDLE_LIMIT);
    var temporaryEnd = staff.temporaryExpiresAt();
    return temporaryEnd != null && temporaryEnd.isBefore(idleEnd) ? temporaryEnd : idleEnd;
  }
}
