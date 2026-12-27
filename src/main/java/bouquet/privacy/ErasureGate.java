package bouquet.privacy;

import bouquet.shared.database.ConcurrencyLimit;
import java.time.Duration;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;

/** 個人情報を消す求めの門（NFR7.43）。違う得意先の求めは同時に 2 件まで。共通の門、確定専用の門、暦の門、社内の読み取りの門とは別で、 それらの席を動かさない。 */
@Component
class ErasureGate {
  static final int SEATS = 2;

  private final ConcurrencyLimit limit = new ConcurrencyLimit(SEATS, WaitBudget.DEFAULT);

  <T> T run(WaitBudget budget, Supplier<T> work) {
    return limit.run(budget.remaining(), work);
  }

  <T> T run(Duration wait, Supplier<T> work) {
    return limit.run(wait, work);
  }

  /** 今使っている席。後始末の確かめに使う。 */
  int inUse() {
    return limit.inUse();
  }
}
