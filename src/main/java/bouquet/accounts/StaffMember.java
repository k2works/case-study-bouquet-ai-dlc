package bouquet.accounts;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** 担当者と、パスワードの情報。accounts の外には渡さない。 */
record StaffMember(
    String staffId,
    String name,
    boolean isAdmin,
    String passwordProof,
    boolean isTemporary,
    @Nullable Instant temporaryExpiresAt,
    int failedCount,
    @Nullable Instant lockedUntil,
    boolean isActive) {

  /** 仮のパスワードのまま、期限を過ぎているか。ちょうどの時刻は、過ぎたとみなす。 */
  boolean hasExpiredTemporaryPassword(Instant now) {
    return isTemporary && temporaryExpiresAt != null && !now.isBefore(temporaryExpiresAt);
  }

  /** ログインを止めている間か。ちょうどの時刻は、解けたとみなす。 */
  boolean isLocked(Instant now) {
    return lockedUntil != null && now.isBefore(lockedUntil);
  }

  @Override
  public String toString() {
    return "StaffMember[" + staffId + "]";
  }
}
