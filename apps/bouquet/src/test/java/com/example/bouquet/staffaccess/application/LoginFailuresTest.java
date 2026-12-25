package com.example.bouquet.staffaccess.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.bouquet.staffaccess.domain.LoginFailure;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u7")
@DisplayName("名前ごとの区切りと、失敗の数の入れ物")
class LoginFailuresTest {

  private static final OffsetDateTime TEN = OffsetDateTime.parse("2026-12-24T10:00:00+09:00");

  private final LoginFailures failures = new LoginFailures();
  private final ExecutorService threads = Executors.newCachedThreadPool();

  @AfterEach
  void stopThreads() {
    threads.shutdownNow();
  }

  @Test
  @DisplayName("名前の鍵の値は 32 バイトで、前後の空白が違う名前は同じ鍵になり、大文字と小文字は分ける")
  void keysByNormalizedName() {
    LoginNameKey key = failures.keyOf(" hanako ");

    assertThat(key.length()).isEqualTo(32);
    assertThat(failures.keyOf("hanako")).isEqualTo(key).hasSameHashCodeAs(key);
    assertThat(failures.keyOf("Hanako")).isNotEqualTo(key);
    assertThat(new LoginFailures().keyOf("hanako")).isNotEqualTo(key);
  }

  @Test
  @DisplayName("入れ物と鍵の型を文字にしても、名前の文字が出ない")
  void neverPrintsNames() {
    LoginNameKey key = failures.keyOf("MARK-name");
    failures.withinLock(key, () -> failures.count(key, TEN));

    assertThat(key.toString()).doesNotContain("MARK");
    assertThat(failures.toString()).doesNotContain("MARK");
  }

  @Test
  @DisplayName("区切りの中で数えると 1 回ずつ増え、捨てると数がなくなる")
  void countsAndClears() {
    LoginNameKey key = failures.keyOf("hanako");

    assertThat(failures.withinLock(key, () -> failures.count(key, TEN)).count()).isEqualTo(1);
    assertThat(failures.withinLock(key, () -> failures.count(key, TEN)).count()).isEqualTo(2);
    assertThat(failures.current(key)).map(LoginFailure::count).contains(2);

    failures.withinLock(
        key,
        () -> {
          failures.clear(key);
          return null;
        });

    assertThat(failures.current(key)).isEmpty();
  }

  @Test
  @DisplayName("15 分を過ぎた数は、数え直すと 1 回目から始まる")
  void countsAgainAfterExpiry() {
    LoginNameKey key = failures.keyOf("hanako");
    for (int i = 0; i < 5; i++) {
      failures.withinLock(key, () -> failures.count(key, TEN));
    }

    LoginFailure counted = failures.withinLock(key, () -> failures.count(key, TEN.plusMinutes(15)));

    assertThat(counted).isEqualTo(LoginFailure.first(TEN.plusMinutes(15)));
  }

  @Test
  @DisplayName("止めているかは、5 回目から 15 分より前だけ")
  void suspendsOnlyWithinFifteenMinutes() {
    LoginNameKey key = failures.keyOf("hanako");
    for (int i = 0; i < 5; i++) {
      failures.withinLock(key, () -> failures.count(key, TEN));
    }

    assertThat(failures.suspends(key, TEN.plusMinutes(14))).isTrue();
    assertThat(failures.suspends(key, TEN.plusMinutes(15))).isFalse();
    assertThat(failures.suspends(failures.keyOf("taro"), TEN)).isFalse();
  }

  @Test
  @DisplayName("同じ名前の区切りは同時に 1 つだけで、違う名前は待たない")
  void separatesNames() throws Exception {
    LoginNameKey hanako = failures.keyOf("hanako");
    CountDownLatch entered = new CountDownLatch(1);
    CountDownLatch release = new CountDownLatch(1);
    Future<?> holding =
        threads.submit(() -> failures.withinLock(hanako, () -> waitFor(entered, release)));
    assertThat(entered.await(2, TimeUnit.SECONDS)).isTrue();

    CompletableFuture<Boolean> other =
        CompletableFuture.supplyAsync(
            () -> failures.withinLock(failures.keyOf("taro"), () -> true), threads);
    CompletableFuture<Boolean> same =
        CompletableFuture.supplyAsync(() -> failures.withinLock(hanako, () -> true), threads);

    assertThat(other.get(1, TimeUnit.SECONDS)).isTrue();
    assertThat(same).isNotDone();
    release.countDown();
    holding.get(2, TimeUnit.SECONDS);
    assertThat(same.get(2, TimeUnit.SECONDS)).isTrue();
  }

  @Test
  @DisplayName("鍵が 2 秒で取れないと故障の例外になり、失敗の数は変わらない")
  void failsWhenLockIsBusy() throws Exception {
    LoginNameKey hanako = failures.keyOf("hanako");
    failures.withinLock(hanako, () -> failures.count(hanako, TEN));
    CountDownLatch entered = new CountDownLatch(1);
    CountDownLatch release = new CountDownLatch(1);
    Future<?> holding =
        threads.submit(() -> failures.withinLock(hanako, () -> waitFor(entered, release)));
    assertThat(entered.await(2, TimeUnit.SECONDS)).isTrue();

    long started = System.nanoTime();
    assertThatThrownBy(() -> failures.withinLock(hanako, () -> failures.count(hanako, TEN)))
        .isInstanceOf(LoginBusyException.class);
    Duration waited = Duration.ofNanos(System.nanoTime() - started);

    assertThat(waited).isBetween(Duration.ofMillis(1900), Duration.ofSeconds(4));
    assertThat(failures.current(hanako)).map(LoginFailure::count).contains(1);
    release.countDown();
    holding.get(2, TimeUnit.SECONDS);
  }

  @Test
  @DisplayName("片付けは、だれも持っていない、数のない鍵を捨て、捨てた直後の試みは新しい鍵を 1 つだけ使う")
  void dropsIdleLocks() throws Exception {
    LoginNameKey hanako = failures.keyOf("hanako");
    failures.withinLock(hanako, () -> true);
    assertThat(failures.lockCount()).isEqualTo(1);

    failures.sweep(TEN);

    assertThat(failures.lockCount()).isZero();
    CountDownLatch entered = new CountDownLatch(1);
    CountDownLatch release = new CountDownLatch(1);
    Future<?> holding =
        threads.submit(() -> failures.withinLock(hanako, () -> waitFor(entered, release)));
    assertThat(entered.await(2, TimeUnit.SECONDS)).isTrue();
    CompletableFuture<Boolean> same =
        CompletableFuture.supplyAsync(() -> failures.withinLock(hanako, () -> true), threads);
    failures.sweep(TEN);

    assertThat(failures.lockCount()).isEqualTo(1);
    assertThat(same).isNotDone();
    release.countDown();
    holding.get(2, TimeUnit.SECONDS);
    assertThat(same.get(2, TimeUnit.SECONDS)).isTrue();
  }

  @Test
  @DisplayName("片付けは 15 分を過ぎた数を消し、読んだあとに区切りの中で増えた数は消さない")
  void sweepRemovesOnlyWhatItRead() {
    LoginNameKey hanako = failures.keyOf("hanako");
    LoginNameKey taro = failures.keyOf("taro");
    failures.withinLock(hanako, () -> failures.count(hanako, TEN));
    failures.withinLock(taro, () -> failures.count(taro, TEN));
    OffsetDateTime later = TEN.plusMinutes(15);

    var read = failures.expiredEntries(later);
    failures.withinLock(hanako, () -> failures.count(hanako, later));
    failures.removeRead(read);

    assertThat(failures.current(hanako)).contains(LoginFailure.first(later));
    assertThat(failures.current(taro)).isEmpty();
  }

  @Test
  @DisplayName("上限に届くと、止めていない名前のうち最後の失敗がいちばん古いものを捨て、止めている名前は捨てない")
  void evictsOldestUnsuspended() {
    LoginFailures small = new LoginFailures(3);
    LoginNameKey suspended = small.keyOf("suspended");
    LoginNameKey oldest = small.keyOf("oldest");
    LoginNameKey newer = small.keyOf("newer");
    for (int i = 0; i < 5; i++) {
      small.withinLock(suspended, () -> small.count(suspended, TEN.minusMinutes(5)));
    }
    small.withinLock(oldest, () -> small.count(oldest, TEN.minusMinutes(3)));
    small.withinLock(newer, () -> small.count(newer, TEN.minusMinutes(1)));

    LoginNameKey fresh = small.keyOf("fresh");
    assertThat(small.makeRoom(fresh, TEN)).isEqualTo(LoginFailures.Room.EVICTED);

    assertThat(small.current(oldest)).isEmpty();
    assertThat(small.current(suspended)).isPresent();
    assertThat(small.current(newer)).isPresent();
    assertThat(small.makeRoom(newer, TEN)).isEqualTo(LoginFailures.Room.AVAILABLE);
  }

  @Test
  @DisplayName("すべてが止めている名前なら、新しい名前には場所がなく、今ある名前には場所がある")
  void fullOfSuspendedNames() {
    LoginFailures small = new LoginFailures(2);
    for (String name : new String[] {"a", "b"}) {
      LoginNameKey key = small.keyOf(name);
      for (int i = 0; i < 5; i++) {
        small.withinLock(key, () -> small.count(key, TEN));
      }
    }

    assertThat(small.makeRoom(small.keyOf("c"), TEN)).isEqualTo(LoginFailures.Room.FULL);
    assertThat(small.makeRoom(small.keyOf("a"), TEN)).isEqualTo(LoginFailures.Room.AVAILABLE);
    assertThat(LoginFailures.CAPACITY).isEqualTo(10_000);
  }

  private static boolean waitFor(CountDownLatch entered, CountDownLatch release) {
    entered.countDown();
    try {
      return release.await(10, TimeUnit.SECONDS);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return false;
    }
  }
}
