package bouquet.ordering;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;

/** 暦の覚え（NFR1.24）。同じ商品、同じ日の計算は 10 秒間使い回し、同時に来た同じ商品の計算は 1 つにまとめる。 計算できなかった暦は覚えない。 */
@Component
class CalendarCache {
  static final Duration LIFETIME = Duration.ofSeconds(10);

  private record Key(String productCode, LocalDate today) {}

  private record Entry(Instant expiresAt, CompletableFuture<Calendar> future) {}

  /** 暦と、覚えから返したか。 */
  record Found(Calendar calendar, boolean isHit) {}

  private final Clock clock;
  private final ConcurrentHashMap<Key, Entry> entries = new ConcurrentHashMap<>();

  CalendarCache(Clock clock) {
    this.clock = clock;
  }

  Found get(String productCode, LocalDate today, Supplier<Calendar> compute) {
    var key = new Key(productCode, today);
    var now = clock.instant();
    entries.values().removeIf(entry -> entry.future().isDone() && !entry.expiresAt().isAfter(now));
    var mine = new CompletableFuture<Calendar>();
    var created = new Entry(now.plus(LIFETIME), mine);
    var existing = entries.putIfAbsent(key, created);
    if (existing != null) {
      var calendar = existing.future().join();
      return new Found(calendar, true);
    }
    try {
      var calendar = compute.get();
      mine.complete(calendar);
      if (!calendar.isComputed()) {
        entries.remove(key, created);
      }
      return new Found(calendar, false);
    } catch (RuntimeException e) {
      entries.remove(key, created);
      mine.completeExceptionally(e);
      throw e;
    }
  }

  void clear() {
    entries.clear();
  }
}
