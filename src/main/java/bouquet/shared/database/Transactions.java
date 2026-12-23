package bouquet.shared.database;

import bouquet.shared.Actor;
import bouquet.shared.Result;
import java.time.Duration;
import java.util.Objects;
import java.util.function.Supplier;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * まとめての確定（K1 の runInOneTransaction）と、同じ時点の読み取り。
 *
 * <p>どの呼び出しも、自動ではやり直さない。仕組みの失敗は例外のまま、呼んだ側に伝える。
 */
@Component
public class Transactions {
  /** 在庫と予定を変える処理の同時の数。ほかの画面が使うつなぎを残すため。 */
  private static final int STOCK_CHANGES = 8;

  private static final Duration STOCK_CHANGE_WAIT = Duration.ofSeconds(5);

  private final TransactionTemplate change;
  private final TransactionTemplate read;
  private final ConcurrencyLimit stockChanges =
      new ConcurrencyLimit(STOCK_CHANGES, STOCK_CHANGE_WAIT);

  private final JdbcClient jdbc;

  public Transactions(PlatformTransactionManager transactionManager, JdbcClient jdbc) {
    this.jdbc = jdbc;
    change = new TransactionTemplate(transactionManager);
    read = new TransactionTemplate(transactionManager);
    read.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
    read.setReadOnly(true);
  }

  /**
   * 処理のまとまりを 1 つとして確定する。
   *
   * <p>できたら全部を確定し、断るか例外なら全部を元に戻す。始まっているまとまりがあれば、それに加わり、自分では確定しない。
   *
   * @param actor 変える人。だれの操作か分からない変更を作らないために、必ず受け取る
   */
  public <T> Result<T> runInOneTransaction(Actor actor, Supplier<Result<T>> work) {
    Objects.requireNonNull(actor, "変える人が要ります。");
    return change.execute(status -> {
      var result = work.get();
      if (!result.isDone()) {
        status.setRollbackOnly();
      }
      return result;
    });
  }

  /**
   * 在庫か予定を変える処理のまとまりを、1 つとして確定する。
   *
   * <p>在庫か予定を変えるまとまりを始める部品は、必ずこれを使う。つなぎを取る前に、同時の数の空きを待つ。
   */
  public <T> Result<T> runChangingStock(Actor actor, Supplier<Result<T>> work) {
    if (TransactionSynchronizationManager.isActualTransactionActive()) {
      return runInOneTransaction(actor, work);
    }
    return stockChanges.run(() -> runInOneTransaction(actor, work));
  }

  /**
   * 断っても、そこまでの変更を確定してから、断りを返す（BR3.14）。
   *
   * <p>例外のときだけ元に戻す。ほかのまとまりの中では、呼んだ側に元に戻されるため使えない。
   */
  public <T> Result<T> runKeepingChanges(Actor actor, Supplier<Result<T>> work) {
    if (TransactionSynchronizationManager.isActualTransactionActive()) {
      throw new IllegalStateException("断っても残す変更は、ほかのまとまりの中では行えません。");
    }
    return runInOneTransaction(actor, () -> Result.done(work.get())).value();
  }

  /**
   * いくつかの読み取りを、同じ時点の内容で行う。
   *
   * <p>始まっているまとまりがあれば、それに加わる。
   */
  public <T> T readAtOnePoint(Supplier<T> work) {
    return read.execute(status -> work.get());
  }

  /**
   * 読み取りを、時間の上限つきで行う。上限を超えた問い合わせは、保存場所が打ち切る。
   *
   * <p>今の取引の中だけの設定（SET LOCAL）のため、つなぎを戻した後には残らない。ただし、それは自分で取引を始めるときだけ言える。
   * 始まっている取引の中では、上限がその取引の終わりまで残り、呼ぶ側の別の問い合わせにも効いてしまうため、<strong>取引の外でだけ</strong>使う。 取引の中で呼ぶと {@link
   * IllegalStateException} になる。
   */
  public <T> T readWithin(Duration limit, Supplier<T> work) {
    if (TransactionSynchronizationManager.isActualTransactionActive()) {
      throw new IllegalStateException("時間の上限つきの読み取りは、ほかの取引の中では行えません。");
    }
    return read.execute(status -> {
      jdbc.sql("SET LOCAL statement_timeout = '" + limit.toMillis() + "ms'").update();
      return work.get();
    });
  }
}
