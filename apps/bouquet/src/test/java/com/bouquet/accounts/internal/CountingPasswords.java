package com.bouquet.accounts.internal;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.security.crypto.password.PasswordEncoder;

/** 本物のパスワードの計算を包み、回数と同時の数を数えます。決めたパスワードの計算だけを、途中で止めておけます。 */
@TestConfiguration(proxyBeanMethods = false)
class CountingPasswords {

  @Bean
  Counter passwordCounter() {
    return new Counter(PasswordHasher.argon2id());
  }

  @Bean
  @Primary
  PasswordHasher countingPasswordHasher(Counter counter) {
    return new PasswordHasher(counter);
  }

  /** 計算を数えます。 */
  static final class Counter implements PasswordEncoder {

    private final PasswordEncoder target;
    private final AtomicInteger running = new AtomicInteger();
    private final AtomicInteger mostRunning = new AtomicInteger();
    private final AtomicInteger total = new AtomicInteger();
    private volatile Hold hold;
    private volatile Runnable beforeEach = () -> {};

    Counter(PasswordEncoder target) {
      this.target = target;
    }

    void reset() {
      total.set(0);
      mostRunning.set(0);
      hold = null;
      beforeEach = () -> {};
    }

    int total() {
      return total.get();
    }

    int mostRunning() {
      return mostRunning.get();
    }

    /** 計算のたびに、その前に動かす処理を決めます。 */
    void beforeEach(Runnable action) {
      beforeEach = action;
    }

    /** このパスワードの計算を、放すまで止めます。 */
    Hold hold(String password, int expected) {
      hold = new Hold(password, new CountDownLatch(expected), new CountDownLatch(1));
      return hold;
    }

    @Override
    public String encode(CharSequence rawPassword) {
      return counted(rawPassword, () -> target.encode(rawPassword));
    }

    @Override
    public boolean matches(CharSequence rawPassword, String encodedPassword) {
      return counted(rawPassword, () -> target.matches(rawPassword, encodedPassword));
    }

    private <T> T counted(CharSequence password, java.util.function.Supplier<T> work) {
      total.incrementAndGet();
      mostRunning.accumulateAndGet(running.incrementAndGet(), Math::max);
      try {
        beforeEach.run();
        Hold held = hold;
        if (held != null && held.password().contentEquals(password)) {
          held.enterAndWait();
        }
        return work.get();
      } finally {
        running.decrementAndGet();
      }
    }
  }

  /** 止めている計算です。閉じると放します。 */
  record Hold(String password, CountDownLatch entered, CountDownLatch released)
      implements AutoCloseable {

    void enterAndWait() {
      entered.countDown();
      await(released);
    }

    /** 決めた数の計算が始まるまで待ちます。 */
    void awaitEntered() {
      await(entered);
    }

    @Override
    public void close() {
      released.countDown();
    }

    private static void await(CountDownLatch latch) {
      try {
        latch.await();
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        throw new IllegalStateException(e);
      }
    }
  }
}
