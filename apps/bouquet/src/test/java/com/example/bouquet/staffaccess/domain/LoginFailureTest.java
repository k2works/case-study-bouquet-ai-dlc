package com.example.bouquet.staffaccess.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.OffsetDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@Tag("u7")
@DisplayName("ログインの失敗の数（止める判断と 0 に戻す判断）")
class LoginFailureTest {

  private static final OffsetDateTime TEN = at("2026-12-24T10:00:00");

  @Test
  @DisplayName("1 回目は、数が 1 で、最後の失敗の時刻が now になる")
  void firstFailureCountsOne() {
    LoginFailure first = LoginFailure.first(TEN);

    assertThat(first.count()).isEqualTo(1);
    assertThat(first.lastFailedAt()).isEqualTo(TEN);
  }

  @ParameterizedTest
  @ValueSource(ints = {1, 2, 3, 4})
  @DisplayName("1 回目から 4 回目は、止めない")
  void doesNotSuspendBeforeFifth(int count) {
    LoginFailure failure = failures(count, TEN);

    assertThat(failure.suspends(TEN)).isFalse();
    assertThat(failure.suspends(TEN.plusMinutes(1))).isFalse();
    assertThat(failure.reachedLimit()).isFalse();
  }

  @Test
  @DisplayName("5 回目で止め始め、最後の失敗 + 15 分より前は止める")
  void suspendsAtFifth() {
    LoginFailure fifth = failures(5, TEN);

    assertThat(fifth.reachedLimit()).isTrue();
    assertThat(fifth.suspends(TEN)).isTrue();
    assertThat(fifth.suspends(TEN.plusMinutes(14))).isTrue();
  }

  @Test
  @DisplayName("5 回目が 10:00:00 のとき、10:14:59 は止め、10:15:00 は止めない（終わりを含まない）")
  void suspensionEndsExclusively() {
    LoginFailure fifth = failures(5, TEN);

    assertThat(fifth.suspends(at("2026-12-24T10:14:59"))).isTrue();
    assertThat(fifth.suspends(at("2026-12-24T10:15:00"))).isFalse();
    assertThat(fifth.suspends(at("2026-12-24T10:15:01"))).isFalse();
  }

  @Test
  @DisplayName("止める条件に下の境目はなく、5 回目より前の now の試みも止める")
  void suspendsEarlierNow() {
    LoginFailure fifth = failures(5, at("2026-12-24T10:00:00.100"));

    assertThat(fifth.suspends(at("2026-12-24T10:00:00.050"))).isTrue();
    assertThat(fifth.suspends(at("2026-12-24T09:59:00"))).isTrue();
  }

  @Test
  @DisplayName("最後の失敗から 15 分たつと、なかったものとして扱う（14 分 59 秒はまだ残る）")
  void expiresAfterFifteenMinutes() {
    LoginFailure third = failures(3, TEN);

    assertThat(third.expired(at("2026-12-24T10:14:59"))).isFalse();
    assertThat(third.expired(at("2026-12-24T10:15:00"))).isTrue();
    assertThat(third.expired(at("2026-12-24T11:00:00"))).isTrue();
  }

  @Test
  @DisplayName("5 回に届いていても、15 分で古くなり、止める状態も同じ境目で終わる")
  void suspendedFailureExpiresAtSameBoundary() {
    LoginFailure fifth = failures(5, TEN);
    OffsetDateTime boundary = at("2026-12-24T10:15:00");

    assertThat(fifth.expired(boundary.minusSeconds(1))).isFalse();
    assertThat(fifth.expired(boundary)).isTrue();
    assertThat(fifth.suspends(boundary)).isFalse();
  }

  @Test
  @DisplayName("次の失敗は数を 1 増やし、最後の失敗の時刻を now にする")
  void nextCountsUp() {
    LoginFailure second = LoginFailure.first(TEN).next(TEN.plusMinutes(1));

    assertThat(second.count()).isEqualTo(2);
    assertThat(second.lastFailedAt()).isEqualTo(TEN.plusMinutes(1));
  }

  @Test
  @DisplayName("数は 5 より増やさない")
  void neverCountsBeyondFive() {
    LoginFailure fifth = failures(5, TEN);

    assertThat(fifth.next(TEN.plusMinutes(1)).count()).isEqualTo(5);
  }

  @Test
  @DisplayName("後から区切りに入った古い now では、最後の失敗の時刻を戻さない（BR33.1 の例）")
  void neverMovesLastFailureBack() {
    LoginFailure fourth = failures(4, at("2026-12-24T09:59:00"));
    LoginFailure fifth = fourth.next(at("2026-12-24T10:00:00.100"));

    LoginFailure later = fifth.next(at("2026-12-24T10:00:00.050"));

    assertThat(fifth.lastFailedAt()).isEqualTo(at("2026-12-24T10:00:00.100"));
    assertThat(later.lastFailedAt()).isEqualTo(at("2026-12-24T10:00:00.100"));
  }

  @Test
  @DisplayName("値は書き換わらず、次の失敗は新しい値になる")
  void isImmutable() {
    LoginFailure first = LoginFailure.first(TEN);

    first.next(TEN.plusMinutes(1));

    assertThat(first).isEqualTo(LoginFailure.first(TEN));
  }

  @Test
  @DisplayName("12 月 31 日 23:50 の 5 回目は、1 月 1 日 0:05 にはまだ止め、0:05 から 15 分の境目はまたがない")
  void suspensionCrossesNewYear() {
    LoginFailure fifth = failures(5, at("2026-12-31T23:50:00"));

    assertThat(fifth.suspends(at("2027-01-01T00:04:59"))).isTrue();
    assertThat(fifth.suspends(at("2027-01-01T00:05:00"))).isFalse();
    assertThat(fifth.expired(at("2027-01-01T00:05:00"))).isTrue();
  }

  @Test
  @DisplayName("2 月 28 日 23:50 の 5 回目は、3 月 1 日 0:05 に止める状態が終わる（うるう年でない年）")
  void suspensionCrossesEndOfFebruary() {
    LoginFailure fifth = failures(5, at("2027-02-28T23:50:00"));

    assertThat(fifth.suspends(at("2027-03-01T00:04:59"))).isTrue();
    assertThat(fifth.suspends(at("2027-03-01T00:05:00"))).isFalse();
  }

  @Test
  @DisplayName("止めている長さと回数の下限は、15 分と 5 回")
  void limits() {
    assertThat(LoginFailure.LIMIT).isEqualTo(5);
    assertThat(LoginFailure.SUSPENSION).hasMinutes(15);
  }

  private static LoginFailure failures(int count, OffsetDateTime lastFailedAt) {
    LoginFailure failure = LoginFailure.first(lastFailedAt);
    for (int i = 1; i < count; i++) {
      failure = failure.next(lastFailedAt);
    }
    return failure;
  }

  private static OffsetDateTime at(String localDateTime) {
    return OffsetDateTime.parse(localDateTime + "+09:00");
  }
}
