package bouquet.ordering;

import bouquet.shared.database.ConcurrencyLimit;
import java.time.Duration;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;

/**
 * 社内の読み取りと、出荷の記録の門（U7。NFR7.36）。2 席、待ちは 3 秒。共通の門、確定専用の門、暦の門とは別。
 *
 * <p>結束指示、出荷の区切り、月ごとの件数、今日の作業の読み取り、出荷が使う。待ちきれなければ BusyException。
 */
@Component
class StaffReadGate {
  static final int SEATS = 2;
  static final Duration WAIT = Duration.ofSeconds(3);

  private final ConcurrencyLimit limit;

  StaffReadGate() {
    this(WAIT);
  }

  StaffReadGate(Duration wait) {
    limit = new ConcurrencyLimit(SEATS, wait);
  }

  <T> T run(Supplier<T> work) {
    return limit.run(work);
  }
}
