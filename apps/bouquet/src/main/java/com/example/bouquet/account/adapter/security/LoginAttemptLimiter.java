package com.example.bouquet.account.adapter.security;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * ログインの失敗の抑制（送信元ごと）
 *
 * <p>同じ送信元（IP アドレス）から、時間枠の中で失敗が上限に達すると、その送信元からのログインの試行を受け付けない。
 * アカウントのロック（同じログイン ID への失敗の上限）は残したまま、攻撃者が 1 つの送信元から多数のアカウントを
 * 次々にロックしてしまう（ロックを使った妨害）ことを抑える。記録は、メモリの中だけに持つ（再起動で消える）。
 */
@Component
public class LoginAttemptLimiter {

    /** 追跡する送信元の数の上限。送信元を偽って増やす攻撃で、メモリが増え続けないようにする。 */
    private static final int DEFAULT_MAX_SOURCES = 10_000;

    private final Clock clock;
    private final int maxFailures;
    private final Duration window;
    private final int maxSources;
    private final Map<String, Deque<Instant>> failures = new ConcurrentHashMap<>();

    @Autowired
    public LoginAttemptLimiter(Clock clock,
                               @Value("${bouquet.account.login-throttle.max-failures:20}") int maxFailures,
                               @Value("${bouquet.account.login-throttle.window-minutes:10}") int windowMinutes) {
        this(clock, maxFailures, windowMinutes, DEFAULT_MAX_SOURCES);
    }

    LoginAttemptLimiter(Clock clock, int maxFailures, int windowMinutes, int maxSources) {
        this.maxSources = maxSources;
        this.clock = clock;
        this.maxFailures = maxFailures;
        this.window = Duration.ofMinutes(windowMinutes);
    }

    /** この送信元からの試行を、いま受け付けないか。 */
    public boolean isBlocked(String source) {
        Deque<Instant> recent = failures.get(source);
        if (recent == null) {
            return false;
        }
        synchronized (recent) {
            purge(recent);
            return recent.size() >= maxFailures;
        }
    }

    /** 失敗を 1 件記録する。 */
    public void recordFailure(String source) {
        if (failures.size() >= maxSources) {
            sweep();
        }
        Deque<Instant> recent = failures.computeIfAbsent(source, key -> new ArrayDeque<>());
        synchronized (recent) {
            purge(recent);
            recent.addLast(clock.instant());
        }
    }

    /** 追跡している送信元の数。 */
    int trackedSources() {
        sweep();
        return failures.size();
    }

    /** 時間枠が過ぎた記録を消し、記録が空になった送信元を追跡から外す。 */
    private void sweep() {
        failures.entrySet().removeIf(entry -> {
            synchronized (entry.getValue()) {
                purge(entry.getValue());
                return entry.getValue().isEmpty();
            }
        });
    }

    /** すべての記録を消す（テストの前後で使う）。 */
    public void reset() {
        failures.clear();
    }

    private void purge(Deque<Instant> recent) {
        Instant limit = clock.instant().minus(window);
        while (!recent.isEmpty() && recent.peekFirst().isBefore(limit)) {
            recent.removeFirst();
        }
    }
}
