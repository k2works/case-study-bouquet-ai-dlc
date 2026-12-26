package bouquet.ordering;

import bouquet.shared.database.ConcurrencyLimit;
import java.time.Duration;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;

/**
 * 結束の列（U7。NFR7.35）。1 席、待ちは 5 秒。結束は共通の門に入る前にここを通り、同時に 1 件だけが門の席を持つ。
 *
 * <p>待っている結束は共通の門の席を持たない。待ちきれなければ BusyException。
 */
@Component
class BundlingLane {
  static final int SEATS = 1;
  static final Duration WAIT = Duration.ofSeconds(5);

  private final ConcurrencyLimit limit;

  BundlingLane() {
    this(WAIT);
  }

  BundlingLane(Duration wait) {
    limit = new ConcurrencyLimit(SEATS, wait);
  }

  <T> T run(Supplier<T> work) {
    return limit.run(work);
  }
}
