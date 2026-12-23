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
    boolean isActive,
    int version,
    @Nullable String updatedBy,
    @Nullable Instant updatedAt) {

  /** 仮のパスワードのまま、期限を過ぎているか。ちょうどの時刻は、過ぎたとみなす。 */
  boolean hasExpiredTemporaryPassword(Instant now) {
    return isTemporary && temporaryExpiresAt != null && !now.isBefore(temporaryExpiresAt);
  }

  /** ログインを止めている間か。ちょうどの時刻は、解けたとみなす。 */
  boolean isLocked(Instant now) {
    return lockedUntil != null && now.isBefore(lockedUntil);
  }

  /** 管理者の画面に渡す形。パスワードの情報を除く。 */
  StaffRecord toRecord() {
    return new StaffRecord(staffId, name, isAdmin, isActive, version, updatedBy, updatedAt);
  }

  @Override
  public String toString() {
    return "StaffMember[" + staffId + "]";
  }
}
