package bouquet.accounts.calculation;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.accounts.calculation.LoginAttemptRules.State;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u5")
@DisplayName("ログインの失敗の数えと締め出し（BR29.4、NFR5.9）")
class LoginAttemptRulesTest {
  private static final Instant NOW = Instant.parse("2026-04-01T00:00:00Z");

  @Test
  @DisplayName("失敗は 1 回ずつ数え、5 回目で 15 分の締め出しになる")
  void locksOnFifthFailure() {
    var state = State.CLEAN;
    for (var i = 1; i <= 4; i++) {
      state = LoginAttemptRules.afterFailure(state, NOW);
      assertThat(state).isEqualTo(new State(i, null));
      assertThat(LoginAttemptRules.isLocked(state, NOW)).isFalse();
    }

    state = LoginAttemptRules.afterFailure(state, NOW);

    assertThat(state).isEqualTo(new State(5, NOW.plusSeconds(15 * 60)));
    assertThat(LoginAttemptRules.isLocked(state, NOW)).isTrue();
  }

  @Test
  @DisplayName("締め出しの間の失敗は、数えも期限も変えない")
  void failureWhileLockedChangesNothing() {
    var locked = new State(5, NOW.plusSeconds(15 * 60));

    assertThat(LoginAttemptRules.afterFailure(locked, NOW.plusSeconds(60))).isEqualTo(locked);
  }

  @Test
  @DisplayName("期限の 1 秒前は締め出され、ちょうどの時刻からは使える")
  void boundaryOfLockTime() {
    var locked = new State(5, NOW.plusSeconds(15 * 60));

    assertThat(LoginAttemptRules.isLocked(locked, NOW.plusSeconds(15 * 60 - 1))).isTrue();
    assertThat(LoginAttemptRules.isLocked(locked, NOW.plusSeconds(15 * 60))).isFalse();
    assertThat(LoginAttemptRules.isLocked(locked, NOW.plusSeconds(15 * 60 + 1))).isFalse();
  }

  @Test
  @DisplayName("期限が過ぎた後の失敗は、0 回から数え直す")
  void restartsAfterLockEnds() {
    var locked = new State(5, NOW.plusSeconds(15 * 60));

    var next = LoginAttemptRules.afterFailure(locked, NOW.plusSeconds(15 * 60));

    assertThat(next).isEqualTo(new State(1, null));
  }

  @Test
  @DisplayName("成功すると 0 回に戻る")
  void successResets() {
    assertThat(LoginAttemptRules.afterSuccess()).isEqualTo(State.CLEAN);
    assertThat(LoginAttemptRules.isLocked(State.CLEAN, NOW)).isFalse();
  }
}
