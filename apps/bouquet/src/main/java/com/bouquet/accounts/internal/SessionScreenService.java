package com.bouquet.accounts.internal;

import com.bouquet.accounts.screen.SessionExpiry;
import com.bouquet.accounts.screen.SessionScreen;
import com.bouquet.shared.Entrance;
import com.bouquet.shared.JapanClock;
import com.bouquet.shared.Result;
import com.bouquet.shared.SessionToken;
import java.time.Duration;
import java.time.OffsetDateTime;
import org.springframework.stereotype.Service;

/** ログインの期限を、画面に伝えます（契約 C2）。 */
@Service
class SessionScreenService implements SessionScreen {

  private static final long NANOS_PER_SECOND = Duration.ofSeconds(1).toNanos();

  private final Entrance entrance;
  private final SessionGuard guard;
  private final JapanClock clock;

  SessionScreenService(Entrance entrance, SessionGuard guard, JapanClock clock) {
    this.entrance = entrance;
    this.guard = guard;
    this.clock = clock;
  }

  @Override
  public Result<SessionExpiry> readExpiry(SessionToken token) {
    return entrance.run("accounts.readExpiry", () -> guard.read(token).map(this::expiryOf));
  }

  @Override
  public Result<SessionExpiry> extend(SessionToken token) {
    return entrance.run("accounts.extend", () -> guard.use(token).map(this::expiryOf));
  }

  @Override
  public Result<SessionExpiry> screenOpened(SessionToken token) {
    return entrance.run("accounts.screenOpened", () -> guard.use(token).map(this::expiryOf));
  }

  private SessionExpiry expiryOf(LoginState state) {
    OffsetDateTime now = clock.now();
    OffsetDateTime expiresAt =
        state
            .lastActivityAt()
            .withOffsetSameInstant(now.getOffset())
            .plus(LoginRules.SESSION_LIFETIME);
    OffsetDateTime warnAt = expiresAt.minus(LoginRules.EXPIRY_WARNING);
    return new SessionExpiry(
        expiresAt, warnAt, secondsBetween(now, warnAt), secondsBetween(now, expiresAt));
  }

  /** 画面が早く動き出さないように、1 秒に満たない残りは切り上げます。 */
  private static long secondsBetween(OffsetDateTime now, OffsetDateTime until) {
    return Math.max(0, Math.ceilDiv(Duration.between(now, until).toNanos(), NANOS_PER_SECOND));
  }
}
