package com.example.bouquet.staffaccess.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.OffsetDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u7")
@DisplayName("ログイン中の状態の 30 分と 24 時間の判断")
class SessionTimeoutTest {

  private static final OffsetDateTime TEN = at("2026-12-24T10:00:00");

  @Test
  @DisplayName("終わる時刻は、最後の操作 + 30 分")
  void expiresThirtyMinutesAfterLastOperation() {
    assertThat(SessionTimeout.expiresAt(TEN)).isEqualTo(at("2026-12-24T10:30:00"));
  }

  @Test
  @DisplayName("最後の操作が 10:00:00 のとき、10:29:59 は使える、10:30:00 は使えない")
  void expiresExclusively() {
    assertThat(SessionTimeout.isExpired(TEN, at("2026-12-24T10:29:59"))).isFalse();
    assertThat(SessionTimeout.isExpired(TEN, at("2026-12-24T10:30:00"))).isTrue();
    assertThat(SessionTimeout.isExpired(TEN, at("2026-12-24T10:30:01"))).isTrue();
  }

  @Test
  @DisplayName("最後に操作した直後は使える")
  void activeRightAfterOperation() {
    assertThat(SessionTimeout.isExpired(TEN, TEN)).isFalse();
  }

  @Test
  @DisplayName("残りの時間はミリ秒で数え、操作した直後は 30 分")
  void remainingIsThirtyMinutesRightAfterOperation() {
    assertThat(SessionTimeout.remaining(TEN, TEN).toMillis()).isEqualTo(30L * 60 * 1000);
  }

  @Test
  @DisplayName("残りの時間は、終わる時刻までの長さ。1 秒前は 1,000 ミリ秒")
  void remainingCountsDown() {
    assertThat(SessionTimeout.remaining(TEN, at("2026-12-24T10:28:00")).toMillis())
        .isEqualTo(2L * 60 * 1000);
    assertThat(SessionTimeout.remaining(TEN, at("2026-12-24T10:29:59")).toMillis())
        .isEqualTo(1000L);
  }

  @Test
  @DisplayName("使えないときの残りの時間は 0 で、負にならない")
  void remainingIsZeroAfterExpiry() {
    assertThat(SessionTimeout.remaining(TEN, at("2026-12-24T10:30:00")).toMillis()).isZero();
    assertThat(SessionTimeout.remaining(TEN, at("2026-12-24T12:00:00")).toMillis()).isZero();
  }

  @Test
  @DisplayName("24 時間操作がない状態は片付けの対象。ちょうどは対象、1 秒前は対象でない")
  void staleAfterTwentyFourHours() {
    assertThat(SessionTimeout.isStale(TEN, at("2026-12-25T10:00:00"))).isTrue();
    assertThat(SessionTimeout.isStale(TEN, at("2026-12-25T09:59:59"))).isFalse();
    assertThat(SessionTimeout.isStale(TEN, at("2026-12-24T10:30:00"))).isFalse();
  }

  @Test
  @DisplayName("片付けの境目は、now − 24 時間")
  void staleBefore() {
    assertThat(SessionTimeout.staleBefore(at("2026-12-25T10:00:00"))).isEqualTo(TEN);
  }

  @Test
  @DisplayName("12 月 31 日 23:45 の最後の操作は、1 月 1 日 0:15 に使えなくなる")
  void expiresAcrossNewYear() {
    OffsetDateTime last = at("2026-12-31T23:45:00");

    assertThat(SessionTimeout.isExpired(last, at("2027-01-01T00:14:59"))).isFalse();
    assertThat(SessionTimeout.isExpired(last, at("2027-01-01T00:15:00"))).isTrue();
    assertThat(SessionTimeout.expiresAt(last)).isEqualTo(at("2027-01-01T00:15:00"));
  }

  @Test
  @DisplayName("2 月 28 日 23:45 の最後の操作は、3 月 1 日 0:15 に使えなくなる（うるう年でない年）")
  void expiresAcrossEndOfFebruary() {
    OffsetDateTime last = at("2027-02-28T23:45:00");

    assertThat(SessionTimeout.isExpired(last, at("2027-03-01T00:14:59"))).isFalse();
    assertThat(SessionTimeout.isExpired(last, at("2027-03-01T00:15:00"))).isTrue();
    assertThat(SessionTimeout.isStale(last, at("2027-03-01T23:45:00"))).isTrue();
  }

  @Test
  @DisplayName("長さは 30 分と 24 時間")
  void lengths() {
    assertThat(SessionTimeout.TIMEOUT).hasMinutes(30);
    assertThat(SessionTimeout.STALE_AFTER).hasHours(24);
  }

  private static OffsetDateTime at(String localDateTime) {
    return OffsetDateTime.parse(localDateTime + "+09:00");
  }
}
