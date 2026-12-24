package bouquet.ordering;

import bouquet.accounts.CustomerAccounts;
import jakarta.annotation.PreDestroy;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.IntUnaryOperator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 期限切れの片付けの間引き（NFR7.22、NFR7.23）。要求の答えは、一括の削除を待たない。
 *
 * <p>呼ばれても、30 秒に 1 回だけ、同時に 1 つだけ、単一の裏のスレッドで動かす。表（下書き、ログインの状態、ログインの試行）ごとに、100 件の削除を最大 20
 * 回まで。共通の門は通らない。20 回とも 100 件を消したら、まだ残りがあるとみなして {@code sweep.backlog} を残す。
 */
@Component
public class SweepThrottle {
  private static final Logger LOG = LoggerFactory.getLogger(SweepThrottle.class);

  /** 間引きの間隔。 */
  public static final Duration INTERVAL = Duration.ofSeconds(30);

  static final int BATCH = 100;
  static final int MAX_ROUNDS = 20;

  /** 1 回の片付けで消した件数。 */
  public record Swept(int drafts, int sessions, int attempts) {}

  private final OrderDrafts drafts;
  private final CustomerAccounts accounts;
  private final Clock clock;
  private final ExecutorService executor =
      Executors.newSingleThreadExecutor(task -> {
        var thread = new Thread(task, "sweep");
        thread.setDaemon(true);
        return thread;
      });
  private final AtomicReference<Instant> lastStarted = new AtomicReference<>(Instant.MIN);
  private final AtomicBoolean running = new AtomicBoolean();

  SweepThrottle(OrderDrafts drafts, CustomerAccounts accounts, Clock clock) {
    this.drafts = drafts;
    this.accounts = accounts;
    this.clock = clock;
  }

  /** 前回から 30 秒たち、動いているものがなければ、裏で片付けを始める。待たずに戻る。始めたら true。 */
  public boolean trigger() {
    var now = clock.instant();
    var last = lastStarted.get();
    if (Duration.between(last, now).compareTo(INTERVAL) < 0) {
      return false;
    }
    if (!running.compareAndSet(false, true)) {
      return false;
    }
    if (!lastStarted.compareAndSet(last, now)) {
      running.set(false);
      return false;
    }
    try {
      executor.execute(() -> {
        try {
          sweepNow("request");
        } catch (RuntimeException e) {
          LOG.atWarn()
              .addKeyValue("event", "sweep.failed")
              .addKeyValue("exception", e.getClass().getName())
              .log("期限切れの片付けに失敗しました。");
        } finally {
          running.set(false);
        }
      });
    } catch (RuntimeException e) {
      running.set(false);
      throw e;
    }
    return true;
  }

  /** 間引かずに、今、片付ける。呼んだスレッドで動く。 */
  public Swept sweepNow(String origin) {
    var swept =
        new Swept(
            drain("draft", origin, limit -> drafts.purgeExpiredDrafts()),
            drain("customer-session", origin, accounts::purgeExpiredSessions),
            drain("customer-login-attempt", origin, accounts::purgeExpiredAttempts));
    return swept;
  }

  private static int drain(String table, String origin, IntUnaryOperator purge) {
    var total = 0;
    var fullRounds = 0;
    for (var round = 0; round < MAX_ROUNDS; round++) {
      var count = purge.applyAsInt(BATCH);
      total += count;
      if (count < BATCH) {
        break;
      }
      fullRounds++;
    }
    if (total > 0) {
      LOG.atInfo()
          .addKeyValue("event", table + ".purged")
          .addKeyValue("count", total)
          .addKeyValue("origin", origin)
          .log("期限切れを消しました。");
    }
    if (fullRounds == MAX_ROUNDS) {
      LOG.atWarn()
          .addKeyValue("event", "sweep.backlog")
          .addKeyValue("table", table)
          .addKeyValue("count", total)
          .log("期限切れが、1 回の片付けで消しきれませんでした。");
    }
    return total;
  }

  @PreDestroy
  void close() {
    executor.shutdownNow();
  }
}
