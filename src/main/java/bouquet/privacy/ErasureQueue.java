package bouquet.privacy;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;

/**
 * 同じ得意先の求めの順番待ち（BR46.5）。先の人の求めが終わるまで、後の人は待つ。待ちは、門の待ちと合わせた 1 つの予算の中。
 *
 * <p>使い終えた得意先の待ち行列は残さない（数えて、0 になったら捨てる）。
 */
@Component
class ErasureQueue {
  /** 予算の中で順番が来なかった。 */
  static final class NotYourTurnException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    NotYourTurnException() {
      super("同じ得意先の求めが進んでいます。");
    }
  }

  private static final class Slot {
    final ReentrantLock lock = new ReentrantLock(true);
    int users;
  }

  private final ConcurrentHashMap<String, Slot> slots = new ConcurrentHashMap<>();

  <T> T run(String customerId, WaitBudget budget, Supplier<T> work) {
    var slot = slots.compute(customerId, (key, existing) -> enter(existing));
    var acquired = false;
    try {
      try {
        acquired = slot.lock.tryLock(budget.remaining().toMillis(), TimeUnit.MILLISECONDS);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
      if (!acquired) {
        throw new NotYourTurnException();
      }
      return work.get();
    } finally {
      if (acquired) {
        slot.lock.unlock();
      }
      slots.compute(customerId, (key, existing) -> leave(existing));
    }
  }

  /** 今、待ち行列を持つ得意先の数。後始末の確かめに使う。 */
  int inUse() {
    return slots.size();
  }

  private static Slot enter(Slot existing) {
    var slot = existing == null ? new Slot() : existing;
    slot.users++;
    return slot;
  }

  private static Slot leave(Slot existing) {
    if (existing == null) {
      return null;
    }
    existing.users--;
    return existing.users <= 0 ? null : existing;
  }
}
