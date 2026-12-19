package com.bouquet.accounts.internal;

import java.time.Duration;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * 同時に行うパスワードの計算の数を抑えます（NFR1.11）。
 *
 * <p>計算は 1 回で 19 MiB のメモリーと 1 つの CPU を使います。別々のアドレスで大量に送られても、ログインしている人の操作を止めないための上限です。
 */
@Component
class HashingSlots {

  static final int LIMIT = 8;
  static final Duration WAIT = Duration.ofSeconds(2);

  private final Semaphore slots;
  private final Duration wait;

  @Autowired
  HashingSlots() {
    this(LIMIT, WAIT);
  }

  HashingSlots(int limit, Duration wait) {
    this.slots = new Semaphore(limit, true);
    this.wait = wait;
  }

  /** 番が来たら処理を動かし、終わったら番を返します。待つ時間の上限までに来なければ、動かさずに故障とします。 */
  <T> T inSlot(Supplier<T> work) {
    enter();
    try {
      return work.get();
    } finally {
      slots.release();
    }
  }

  private void enter() {
    try {
      if (!slots.tryAcquire(wait.toNanos(), TimeUnit.NANOSECONDS)) {
        throw new IllegalStateException("パスワードの計算の番が、時間内に来ませんでした");
      }
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(e);
    }
  }
}
