package bouquet.privacy;

import bouquet.privacy.backup.AdvisoryLock;
import bouquet.privacy.backup.LockProof;
import bouquet.privacy.calculation.DailySchedule;
import bouquet.shared.Actor;
import bouquet.shared.ServiceFlag;
import bouquet.shared.database.DatabaseProperties;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 1 日 1 回の処理（BR50.1）。6 つの段を順に行い、1 つの段が失敗してもほかを行う。
 *
 * <p>時計は日本時間の 2:00 と、動かなかった日の追い付き（起動の 5 分後から 1 時間ごと）。どちらも専用の単一スレッド（daily）に渡すだけ。休止の間は行わず、
 * 勧告ロックを取れなければ飛ばす。
 */
@Component
class DailyRunner {
  static final String RESUME_REQUESTS = "resume-requests";
  static final String RETENTION = "retention";
  static final String PURGE = "purge";
  static final String BACKUP = "backup";
  static final String BACKUP_CLEANUP = "backup-cleanup";
  static final String LEDGER_CLEANUP = "ledger-cleanup";

  private static final Logger LOG = LoggerFactory.getLogger(DailyRunner.class);
  private static final Actor ACTOR = Actor.system("daily-run");

  /** 取ったロック。閉じれば外れる。 */
  interface Held extends LockProof, AutoCloseable {
    @Override
    void close();
  }

  /** ロックの取り方。取れなければ空。 */
  @FunctionalInterface
  interface LockSource {
    Optional<Held> tryAcquire();
  }

  /**
   * 段 1 つの結果。
   *
   * @param outcome succeeded、failed、skipped
   * @param count 件数。ないときは 0
   * @param hint 失敗の手がかり（種類だけ。個人情報を含まない）
   */
  record StepResult(String name, String outcome, int count, String hint) {}

  /** 1 回の結果。ロックを取れず飛ばしたときは、段が空で skipped が true。 */
  record DailyResult(List<StepResult> steps, boolean skipped) {
    boolean failed() {
      return steps.stream().anyMatch(step -> step.outcome().equals("failed"));
    }
  }

  private final DailySteps steps;
  private final DailyRunStore store;
  private final ErasureStore entries;
  private final ServiceFlag flag;
  private final Clock clock;
  private final LockSource lockSource;
  private final ExecutorService executor =
      Executors.newSingleThreadExecutor(task -> {
        var thread = new Thread(task, "daily");
        thread.setDaemon(true);
        return thread;
      });

  @Autowired
  DailyRunner(
      DailySteps steps,
      DailyRunStore store,
      ErasureStore entries,
      ServiceFlag flag,
      Clock clock,
      DatabaseProperties database) {
    this(steps, store, entries, flag, clock, lockOf(database));
  }

  DailyRunner(
      DailySteps steps,
      DailyRunStore store,
      ErasureStore entries,
      ServiceFlag flag,
      Clock clock,
      LockSource lockSource) {
    this.steps = steps;
    this.store = store;
    this.entries = entries;
    this.flag = flag;
    this.clock = clock;
    this.lockSource = lockSource;
  }

  private static LockSource lockOf(DatabaseProperties database) {
    return () ->
        AdvisoryLock.tryAcquire(database.settings())
            .map(lock ->
                new Held() {
                  @Override
                  public boolean isHeld() {
                    return lock.isHeld();
                  }

                  @Override
                  public void close() {
                    lock.close();
                  }
                });
  }

  /** 日本時間の 2:00。仕事は専用のスレッドに渡すだけ。 */
  @Scheduled(cron = "0 0 2 * * *", zone = "Asia/Tokyo")
  void scheduled() {
    executor.execute(this::runIfDueQuietly);
  }

  /** 動かなかった日の追い付き。起動の 5 分後から 1 時間ごとに確かめる。 */
  @Scheduled(initialDelayString = "PT5M", fixedDelayString = "PT1H")
  void catchUp() {
    executor.execute(this::runIfDueQuietly);
  }

  private void runIfDueQuietly() {
    try {
      runIfDue();
    } catch (RuntimeException e) {
      LOG.atError()
          .addKeyValue("event", "daily.run-failed")
          .setCause(e)
          .log("1 日 1 回の処理を始められませんでした。");
    }
  }

  /** 今日まだ始めておらず、休止でなく、2:00 を過ぎていれば行う。行わなければ空。 */
  Optional<DailyResult> runIfDue() {
    var last = store.read().map(DailyRunStore.DailyRunRecord::startedAt).orElse(null);
    var decision = DailySchedule.decide(clock.instant(), last, flag.isSuspended());
    if (decision != DailySchedule.Decision.RUN) {
      if (decision == DailySchedule.Decision.SKIP_SUSPENDED) {
        LOG.atInfo()
            .addKeyValue("event", "daily.run-skipped")
            .addKeyValue("reason", "suspended")
            .log("休止の間のため、1 日 1 回の処理を行いませんでした。");
      }
      return Optional.empty();
    }
    var result = run(false);
    return result.skipped() ? Optional.empty() : Optional.of(result);
  }

  /** 6 つの段を順に行う。ロックを取れなければ飛ばす。manual は手で動かしたとき。 */
  DailyResult run(boolean manual) {
    var held = lockSource.tryAcquire();
    if (held.isEmpty()) {
      LOG.atInfo()
          .addKeyValue("event", "daily.run-skipped")
          .addKeyValue("reason", "already-running")
          .log("ほかの処理が動いているため、1 日 1 回の処理を行いませんでした。");
      return new DailyResult(List.of(), true);
    }
    try (var lock = held.get()) {
      var started = clock.instant();
      store.write(new DailyRunStore.DailyRunRecord(started, null, "running", 0, 0));
      var results = new ArrayList<StepResult>();
      results.add(counted(RESUME_REQUESTS, () -> steps.resumeRequests(manual)));
      results.add(counted(RETENTION, steps::retention));
      results.add(counted(PURGE, steps::purge));
      results.add(backup(lock));
      results.add(counted(BACKUP_CLEANUP, steps::backupCleanup));
      results.add(counted(LEDGER_CLEANUP, steps::ledgerCleanup));
      var result = new DailyResult(List.copyOf(results), false);
      for (var step : results) {
        LOG.atInfo()
            .addKeyValue("event", "daily.step-completed")
            .addKeyValue("step", step.name())
            .addKeyValue("outcome", step.outcome())
            .addKeyValue("count", step.count())
            .addKeyValue("reason", step.hint())
            .log("1 日 1 回の処理の段が終わりました。");
      }
      LOG.atInfo()
          .addKeyValue("event", "daily.run-completed")
          .addKeyValue("millis", clock.instant().toEpochMilli() - started.toEpochMilli())
          .addKeyValue(
              "succeededSteps", results.stream().filter(s -> !s.outcome().equals("failed")).count())
          .addKeyValue(
              "failedSteps", results.stream().filter(s -> s.outcome().equals("failed")).count())
          .addKeyValue("mode", manual ? "command" : "scheduled")
          .log("1 日 1 回の処理が終わりました。");
      store.write(
          new DailyRunStore.DailyRunRecord(
              started, clock.instant(), result.failed() ? "failed" : "ok", 0, 0));
      record(result);
      return result;
    }
  }

  private StepResult backup(LockProof lock) {
    try {
      if (!lock.isHeld()) {
        return new StepResult(BACKUP, "failed", 0, "lock-lost");
      }
      var result = steps.backup(lock);
      return new StepResult(BACKUP, result.outcome(), 0, result.hint());
    } catch (RuntimeException e) {
      return failed(BACKUP, e);
    }
  }

  private StepResult counted(String name, Supplier<Integer> work) {
    try {
      return new StepResult(name, "succeeded", work.get(), "");
    } catch (RuntimeException e) {
      return failed(name, e);
    }
  }

  private static StepResult failed(String name, RuntimeException e) {
    LOG.atError()
        .addKeyValue("event", "daily.step-failed")
        .addKeyValue("step", name)
        .setCause(e)
        .log("1 日 1 回の処理の段が失敗しました。ほかの段は続けます。");
    return new StepResult(name, "failed", 0, e.getClass().getSimpleName());
  }

  /** 段ごとの結果と件数を言葉で、操作の記録に 1 件残す。個人情報と注文番号は入れない。 */
  private void record(DailyResult result) {
    var text = new StringBuilder("1 日 1 回の処理: ");
    for (var step : result.steps()) {
      text.append(step.name())
          .append(' ')
          .append(
              switch (step.outcome()) {
                case "succeeded" -> "成功";
                case "skipped" -> "飛ばした";
                default -> "失敗";
              });
      if (step.count() > 0) {
        text.append(' ').append(step.count()).append(" 件");
      }
      if (!step.hint().isEmpty()) {
        text.append('（').append(step.hint()).append('）');
      }
      text.append("、");
    }
    try {
      entries.recordDailyRun(ACTOR, text.toString());
    } catch (RuntimeException e) {
      LOG.atWarn()
          .addKeyValue("event", "daily.record-failed")
          .setCause(e)
          .log("1 日 1 回の処理の結果を操作の記録に残せませんでした。");
    }
  }
}
