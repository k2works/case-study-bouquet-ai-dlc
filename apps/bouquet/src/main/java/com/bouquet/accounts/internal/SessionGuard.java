package com.bouquet.accounts.internal;

import com.bouquet.shared.EventLog;
import com.bouquet.shared.JapanClock;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import com.bouquet.shared.SessionToken;
import java.time.OffsetDateTime;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** ログインが使えるかどうかを決め、使ったことを記録します。期限と、スタッフの停止を見るのは、ここだけです（BR10.1、BR12.5）。 */
@Component
class SessionGuard {

  private final LoginSessionStore sessions;
  private final JapanClock clock;

  SessionGuard(LoginSessionStore sessions, JapanClock clock) {
    this.sessions = sessions;
    this.clock = clock;
  }

  /** 使えるログインを読みます。期限は延ばしません。 */
  Result<LoginState> read(SessionToken token) {
    return usableAt(token, clock.now());
  }

  /** 使えるログインを読み、最後の操作の日時を今にして、期限を延ばします（BR10.2）。 */
  Result<LoginState> use(SessionToken token) {
    OffsetDateTime now = clock.now();
    return usableAt(token, now)
        .map(state -> {
          if (state.lastActivityAt().isAfter(now.minus(LoginRules.ACTIVITY_STEP))) {
            return state;
          }
          sessions.recordActivity(SessionTokens.idOf(token), now);
          return state.usedAt(now);
        });
  }

  private Result<LoginState> usableAt(SessionToken token, OffsetDateTime now) {
    Optional<LoginState> found =
        token.isPresent() ? sessions.find(SessionTokens.idOf(token)) : Optional.empty();
    if (found.isEmpty()) {
      return Result.refused(RefusalReason.NOT_LOGGED_IN);
    }
    LoginState state = found.get();
    if (!state.active()) {
      EventLog.staffInactive();
      return Result.refused(RefusalReason.NOT_LOGGED_IN);
    }
    return state.isExpired(now) ? Result.refused(RefusalReason.SESSION_EXPIRED) : Result.ok(state);
  }
}
