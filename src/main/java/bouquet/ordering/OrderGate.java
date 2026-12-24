package bouquet.ordering;

import bouquet.shared.database.ConcurrencyLimit;
import java.time.Duration;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;

/**
 * 注文の確定の門（NFR7.19）。6 席。待ちは 5 秒で、空かなければ BusyException にして、何も始めない。
 *
 * <p>共通の門（8 席）の残りを、U3、U4 の書き込みのために残す。席は、例外のときも必ず返る。
 */
@Component
class OrderGate {
  /** 確定の同時の数。 */
  static final int SEATS = 6;

  static final Duration WAIT = Duration.ofSeconds(5);

  private final ConcurrencyLimit limit;

  OrderGate() {
    this(WAIT);
  }

  /** 待ちの長さを決める。テストが短くして使う。 */
  OrderGate(Duration wait) {
    limit = new ConcurrencyLimit(SEATS, wait);
  }

  <T> T run(Supplier<T> work) {
    return limit.run(work);
  }
}
