package bouquet.ordering;

import java.time.Duration;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * 同時に呼ばれた読み取りを 1 回にまとめ、成功した結果を短い間だけ共有する（U7。今日の作業の 2 つの登録が、同じ読み取りを使うため）。
 *
 * <p>失敗は取り置かない。待っている呼び出しは、割り込みで抜けられる。
 */
final class SingleFlight<T> {
  private final long keepNanos;
  private final LongSupplier nanos;
  private final ReentrantLock lock = new ReentrantLock();
  private @Nullable T kept;
  private long keptAt;

  SingleFlight(Duration keep) {
    this(keep, System::nanoTime);
  }

  SingleFlight(Duration keep, LongSupplier nanos) {
    this.keepNanos = keep.toNanos();
    this.nanos = nanos;
  }

  T get(Supplier<T> load) {
    try {
      lock.lockInterruptibly();
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("読み取りを待つ途中で止められました。", e);
    }
    try {
      var now = nanos.getAsLong();
      var current = kept;
      if (current != null && now - keptAt < keepNanos) {
        return current;
      }
      var loaded = load.get();
      kept = loaded;
      keptAt = nanos.getAsLong();
      return loaded;
    } finally {
      lock.unlock();
    }
  }
}
