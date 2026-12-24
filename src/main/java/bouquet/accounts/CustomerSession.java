package bouquet.accounts;

import java.time.Duration;
import java.time.Instant;

/** 得意先のログインの状態と、その得意先。 */
record CustomerSession(Customer customer, Instant lastUsedAt) {
  /** 操作がないまま使える時間（BR29.6）。 */
  static final Duration IDLE_LIMIT = Duration.ofMinutes(60);

  boolean isIdleExpired(Instant now) {
    return !now.isBefore(lastUsedAt.plus(IDLE_LIMIT));
  }
}
