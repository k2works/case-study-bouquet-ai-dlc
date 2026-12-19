package bouquet.shared.database;

import java.time.Duration;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * 同時に動かす処理の数の上限。
 *
 * <p>保存場所へのつなぎを取る前に空きを待つことで、待っている処理がつなぎを使い切ることを防ぐ。
 */
public class ConcurrencyLimit {
  private final Semaphore permits;
  private final Duration wait;

  public ConcurrencyLimit(int permits, Duration wait) {
    this.permits = new Semaphore(permits, true);
    this.wait = wait;
  }

  /** 空きを待ってから動かす。空きが出なければ BusyException とし、何も動かさない。 */
  public <T> T run(Supplier<T> work) {
    acquire();
    try {
      return work.get();
    } finally {
      permits.release();
    }
  }

  private void acquire() {
    try {
      if (!permits.tryAcquire(wait.toMillis(), TimeUnit.MILLISECONDS)) {
        throw new BusyException("同時に動かせる数の空きが、時間内に出ませんでした。");
      }
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new BusyException("空きを待つ途中で止められました。");
    }
  }
}
