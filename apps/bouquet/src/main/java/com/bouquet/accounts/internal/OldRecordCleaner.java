package com.bouquet.accounts.internal;

import com.bouquet.shared.EntranceSteps;
import com.bouquet.shared.EventLog;
import com.bouquet.shared.JapanClock;
import java.time.OffsetDateTime;
import org.springframework.stereotype.Component;

/** 使い終わったログインの状態と、古い失敗の記録を、ログインと会員登録の後に少しずつ消します（BR10.7）。 */
@Component
class OldRecordCleaner {

  private final LoginFailureStore failures;
  private final LoginSessionStore sessions;
  private final StepLimits limits;
  private final JapanClock clock;

  OldRecordCleaner(
      LoginFailureStore failures, LoginSessionStore sessions, StepLimits limits, JapanClock clock) {
    this.failures = failures;
    this.sessions = sessions;
    this.limits = limits;
    this.clock = clock;
  }

  /** 別の保存のまとまりで消します。失敗しても、ログインの結果は変えず、注意のログだけを残します（NFR8.9）。 */
  void clean(EntranceSteps steps, StepLimits.Watch watch) {
    if (!watch.hasTimeToClean()) {
      return;
    }
    try {
      steps.save(() -> {
        limits.limitThisSave();
        OffsetDateTime now = clock.now();
        return failures.removeOld(now) + sessions.removeOld(now);
      });
    } catch (RuntimeException failure) {
      EventLog.cleanupFailed(failure);
    }
  }
}
