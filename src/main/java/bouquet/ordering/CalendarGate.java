package bouquet.ordering;

import bouquet.shared.database.ConcurrencyLimit;
import java.time.Duration;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;

/** 暦の計算の門（NFR1.30）。6 席、待ちは 3 秒。確定の門とは別。待ちきれなければ BusyException。 */
@Component
class CalendarGate {
  static final int SEATS = 6;
  static final Duration WAIT = Duration.ofSeconds(3);

  private final ConcurrencyLimit limit;

  CalendarGate() {
    this(WAIT);
  }

  CalendarGate(Duration wait) {
    limit = new ConcurrencyLimit(SEATS, wait);
  }

  <T> T run(Supplier<T> work) {
    return limit.run(work);
  }
}
