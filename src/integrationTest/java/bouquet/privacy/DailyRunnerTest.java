package bouquet.privacy;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.privacy.calculation.ErasureProgress;
import bouquet.shared.ServiceFlag;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u8")
@DisplayName("1 日 1 回の処理（BR50.1、BR50.2、BR47.3、BR47.4。NFR7.48、NFR10.36、NFR1.57、NFR15.9）")
class DailyRunnerTest {
  private static PrivacyCase privacy;

  @BeforeAll
  static void start() {
    privacy = new PrivacyCase();
  }

  @AfterAll
  static void stop() {
    privacy.close();
  }

  @BeforeEach
  void prepare() {
    privacy.clear();
    privacy.owner().sql("UPDATE service_state SET is_suspended = false, reason = NULL").update();
    privacy.app.get(ServiceFlag.class).clear();
  }

  /** 段の動きを記録し、指定の段だけ失敗させる。 */
  private static final class Steps implements DailySteps {
    final List<String> called = new ArrayList<>();
    final java.util.Set<String> failing = new java.util.HashSet<>();

    private int step(String name, int count) {
      called.add(name);
      if (failing.contains(name)) {
        throw new IllegalStateException("失敗 " + name);
      }
      return count;
    }

    @Override
    public int resumeRequests(boolean manual) {
      return step(DailyRunner.RESUME_REQUESTS, 1);
    }

    @Override
    public int retention() {
      return step(DailyRunner.RETENTION, 2);
    }

    @Override
    public int purge() {
      return step(DailyRunner.PURGE, 3);
    }

    @Override
    public BackupStepResult backup(bouquet.privacy.backup.LockProof lock) {
      called.add(DailyRunner.BACKUP);
      if (failing.contains(DailyRunner.BACKUP)) {
        return new BackupStepResult("failed", "dump-failed");
      }
      return new BackupStepResult("succeeded", "");
    }

    @Override
    public int backupCleanup() {
      return step(DailyRunner.BACKUP_CLEANUP, 4);
    }

    @Override
    public int ledgerCleanup() {
      return step(DailyRunner.LEDGER_CLEANUP, 5);
    }
  }

  private DailyRunner runner(Steps steps) {
    return new DailyRunner(
        steps,
        privacy.app.get(DailyRunStore.class),
        privacy.app.get(ErasureStore.class),
        privacy.app.get(ServiceFlag.class),
        privacy.app.get(java.time.Clock.class),
        FREE);
  }

  /** 取れるロック。 */
  private static final DailyRunner.LockSource FREE = () -> Optional.of(new FakeHeld());

  /** 取れないロック（ほかの処理が持っている）。 */
  private static final DailyRunner.LockSource BUSY = Optional::empty;

  private static final class FakeHeld implements DailyRunner.Held {
    @Override
    public boolean isHeld() {
      return true;
    }

    @Override
    public void close() {
      // 何も持っていない。
    }
  }

  @Test
  @DisplayName("6 つの段を順に行い、結果を記録に残す。操作の記録に 1 件、個人情報と注文番号は入らない")
  void runsSixStepsInOrder() {
    var steps = new Steps();

    var result = runner(steps).run(false);

    assertThat(steps.called)
        .containsExactly(
            "resume-requests", "retention", "purge", "backup", "backup-cleanup", "ledger-cleanup");
    assertThat(result.steps())
        .extracting(DailyRunner.StepResult::outcome)
        .containsOnly("succeeded");
    assertThat(privacy.app.get(DailyRunStore.class).read())
        .hasValueSatisfying(record -> {
          assertThat(record.outcome()).isEqualTo("ok");
          assertThat(record.finishedAt()).isNotNull();
        });
    assertThat(
            privacy.count(
                "SELECT count(*) FROM operation_entry WHERE operation_kind = 'system.daily-run'"))
        .isEqualTo(1);
    var content =
        privacy
            .owner()
            .sql("SELECT content FROM operation_entry WHERE operation_kind = 'system.daily-run'")
            .query(String.class)
            .single();
    assertThat(content).contains("resume-requests", "backup-cleanup").doesNotContain("O0");
  }

  @Test
  @DisplayName("1 つの段が失敗しても、ほかを行う。失敗した段は結果に残り、全体は failed")
  void aFailedStepDoesNotStopTheOthers() {
    var steps = new Steps();
    steps.failing.add("retention");
    steps.failing.add("backup");

    var result = runner(steps).run(false);

    assertThat(steps.called).hasSize(6);
    assertThat(result.steps())
        .filteredOn(step -> step.outcome().equals("failed"))
        .extracting(DailyRunner.StepResult::name)
        .containsExactly("retention", "backup");
    assertThat(privacy.app.get(DailyRunStore.class).read().orElseThrow().outcome())
        .isEqualTo("failed");
  }

  @Test
  @DisplayName("休止の間は行わず、始めた時刻を更新しない。休止を終えた後に追い付く")
  void skipsWhileSuspended() {
    var steps = new Steps();
    privacy.app.get(ServiceFlag.class).suspend(ServiceFlag.RESTORING);

    var result = runner(steps).runIfDue();

    assertThat(result).isEmpty();
    assertThat(steps.called).isEmpty();
    assertThat(privacy.app.get(DailyRunStore.class).read()).isEmpty();

    privacy.app.get(ServiceFlag.class).clear();
    assertThat(runner(steps).runIfDue()).isPresent();
  }

  @Test
  @DisplayName("追い付き: 今日まだ一度も始めていないときだけ行う。同じ日の 2 回目は行わない")
  void catchesUpOnlyOncePerDay() {
    var steps = new Steps();
    var runner = runner(steps);

    assertThat(runner.runIfDue()).isPresent();
    assertThat(runner.runIfDue()).isEmpty();
    assertThat(steps.called).hasSize(6);
  }

  @Test
  @DisplayName("勧告ロックを取れなければ、飛ばす（ほかの処理が動いている）")
  void skipsWhenAnotherRuns() {
    var steps = new Steps();
    var busy =
        new DailyRunner(
            steps,
            privacy.app.get(DailyRunStore.class),
            privacy.app.get(ErasureStore.class),
            privacy.app.get(ServiceFlag.class),
            privacy.app.get(java.time.Clock.class),
            BUSY);

    assertThat(busy.runIfDue()).isEmpty();
    assertThat(steps.called).isEmpty();
  }

  @Test
  @DisplayName("終えた求めの記録は、31 日たち、前の控えが残っていなければ消す。新しい求めは消さない")
  void ledgerCleanupDeletesOnlyOldFinishedRequests() throws Exception {
    var ledger = privacy.app.get(ErasureLedger.class);
    var old = ErasureLedger.newRequestId();
    var recent = ErasureLedger.newRequestId();
    var open = ErasureLedger.newRequestId();
    var customer = privacy.customer();
    var longAgo = Instant.parse("2026-10-01T00:00:00Z");
    var lately = Instant.parse("2026-12-20T00:00:00Z");
    for (var step : List.of(ErasureProgress.CHECKING, ErasureProgress.DECLINED)) {
      ledger.write(
          old, customer, step, LocalDate.of(2026, 10, 1), longAgo, Optional.of("unshipped"));
    }
    for (var step : List.of(ErasureProgress.CHECKING, ErasureProgress.DECLINED)) {
      ledger.write(
          recent, customer, step, LocalDate.of(2026, 12, 20), lately, Optional.of("unshipped"));
    }
    ledger.write(
        open,
        customer,
        ErasureProgress.CHECKING,
        LocalDate.of(2026, 10, 1),
        longAgo,
        Optional.empty());

    var deleted = privacy.app.get(DefaultDailySteps.class).ledgerCleanup();

    assertThat(deleted).isEqualTo(1);
    assertThat(ledger.scan())
        .extracting(ErasureLedger.Request::requestId)
        .containsExactlyInAnyOrder(recent, open);
  }
}
