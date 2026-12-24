package bouquet.accounts;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * 得意先の 1 行。パスワードの情報を持つため、パッケージの外へ出さない。
 *
 * <p>個人情報を消した後は、name、email、passwordProof が null になる。
 */
record Customer(
    String customerId,
    @Nullable String name,
    @Nullable String email,
    @Nullable String passwordProof,
    boolean isTemporary,
    @Nullable Instant temporaryExpiresAt,
    boolean isActive,
    @Nullable Instant anonymizedAt,
    int version,
    Instant createdAt) {

  /** ログインやログインの状態を使える得意先か。停止中と、個人情報を消した得意先は使えない。 */
  boolean isUsable() {
    return isActive && anonymizedAt == null;
  }

  boolean hasExpiredTemporaryPassword(Instant now) {
    return isTemporary && temporaryExpiresAt != null && !now.isBefore(temporaryExpiresAt);
  }
}
