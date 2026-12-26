package com.example.bouquet.account.adapter.security;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class LoginAttemptLimiterTest {

    private static final Instant START = Instant.parse("2026-06-01T01:00:00Z");

    private static class MutableClock extends Clock {
        Instant now = START;

        @Override
        public java.time.ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private final MutableClock clock = new MutableClock();
    private final LoginAttemptLimiter limiter = new LoginAttemptLimiter(clock, 3, 10);

    @Test
    void 失敗が上限に達するまでは_ブロックしない() {
        limiter.recordFailure("10.0.0.1");
        limiter.recordFailure("10.0.0.1");

        assertThat(limiter.isBlocked("10.0.0.1")).isFalse();
    }

    @Test
    void 時間枠の中で失敗が上限に達すると_その送信元をブロックする() {
        for (int i = 0; i < 3; i++) {
            limiter.recordFailure("10.0.0.1");
        }

        assertThat(limiter.isBlocked("10.0.0.1")).isTrue();
    }

    @Test
    void ブロックは_ほかの送信元に及ばない() {
        for (int i = 0; i < 3; i++) {
            limiter.recordFailure("10.0.0.1");
        }

        assertThat(limiter.isBlocked("10.0.0.2")).isFalse();
    }

    @Test
    void 時間枠が過ぎると_ブロックが解ける() {
        for (int i = 0; i < 3; i++) {
            limiter.recordFailure("10.0.0.1");
        }
        clock.now = START.plus(Duration.ofMinutes(10)).plusSeconds(1);

        assertThat(limiter.isBlocked("10.0.0.1")).isFalse();
    }

    @Test
    void 古い失敗は数えない() {
        limiter.recordFailure("10.0.0.1");
        limiter.recordFailure("10.0.0.1");
        clock.now = START.plus(Duration.ofMinutes(11));
        limiter.recordFailure("10.0.0.1");

        assertThat(limiter.isBlocked("10.0.0.1")).isFalse();
    }

    @Test
    void リセットすると_すべての記録が消える() {
        for (int i = 0; i < 3; i++) {
            limiter.recordFailure("10.0.0.1");
        }
        limiter.reset();

        assertThat(limiter.isBlocked("10.0.0.1")).isFalse();
    }

    @Test
    void 時間枠が過ぎた送信元の記録は_追跡から外れる() {
        limiter.recordFailure("10.0.0.1");
        limiter.recordFailure("10.0.0.2");
        clock.now = START.plus(Duration.ofMinutes(11));

        limiter.recordFailure("10.0.0.3");

        assertThat(limiter.trackedSources()).isEqualTo(1);
    }

    @Test
    void 追跡する送信元の数には上限があり_上限を超えると期限切れの記録を掃除する() {
        LoginAttemptLimiter small = new LoginAttemptLimiter(clock, 3, 10, 2);
        small.recordFailure("10.0.0.1");
        small.recordFailure("10.0.0.2");
        clock.now = START.plus(Duration.ofMinutes(11));

        small.recordFailure("10.0.0.3");
        small.recordFailure("10.0.0.4");

        assertThat(small.trackedSources()).isLessThanOrEqualTo(2);
    }
}
