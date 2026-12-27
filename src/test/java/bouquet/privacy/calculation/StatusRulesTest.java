package bouquet.privacy.calculation;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.privacy.calculation.StatusRules.Input;
import bouquet.privacy.calculation.StatusRules.Warning;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u8")
@DisplayName("status の警告 10 の閾値（NFR10.39、NFR10.40）")
class StatusRulesTest {
  private static final Instant NOW = Instant.parse("2026-12-26T01:00:00Z");

  private static Input healthy() {
    return new Input(
        NOW,
        NOW.minus(Duration.ofHours(26)),
        true,
        null,
        false,
        false,
        StatusRules.MIN_FREE_BYTES,
        0700,
        0600,
        NOW.minus(Duration.ofHours(10)),
        false,
        0,
        false);
  }

  private static List<Warning> warnings(Input input) {
    return StatusRules.warningsOf(input);
  }

  @Test
  @DisplayName("通常の状態（控えは 26 時間前、空きは閾値ちょうど、0700 と 0600）では警告がない")
  void healthyHasNoWarnings() {
    assertThat(warnings(healthy())).isEmpty();
  }

  @Test
  @DisplayName("控えを 2 日以上作れていない。47 時間 59 分は警告なし、48 時間から警告。1 つもなければ警告")
  void backupFreshness() {
    var almost = healthy().withLastBackupAt(NOW.minus(Duration.ofDays(2)).plusSeconds(1));
    var exactly = healthy().withLastBackupAt(NOW.minus(Duration.ofDays(2)));
    var never = healthy().withLastBackupAt(null);

    assertThat(warnings(almost)).isEmpty();
    assertThat(warnings(exactly)).containsExactly(Warning.BACKUP_STALE);
    assertThat(warnings(never)).containsExactly(Warning.BACKUP_STALE);
  }

  @Test
  @DisplayName("求めの記録を書けない")
  void ledgerNotWritable() {
    assertThat(warnings(healthy().withLedgerWritable(false)))
        .containsExactly(Warning.LEDGER_NOT_WRITABLE);
  }

  @Test
  @DisplayName("止まっている求めが 1 時間以上残る。59 分 59 秒は警告なし")
  void stalledRequest() {
    var almost = healthy().withOldestStalledAt(NOW.minus(Duration.ofHours(1)).plusSeconds(1));
    var exactly = healthy().withOldestStalledAt(NOW.minus(Duration.ofHours(1)));

    assertThat(warnings(almost)).isEmpty();
    assertThat(warnings(exactly)).containsExactly(Warning.STALLED_REQUEST);
  }

  @Test
  @DisplayName("控えを消せていない")
  void cleanupFailed() {
    assertThat(warnings(healthy().withBackupCleanupFailed(true)))
        .containsExactly(Warning.BACKUP_CLEANUP_FAILED);
    assertThat(warnings(healthy().withExpiredBackupRemains(true)))
        .containsExactly(Warning.BACKUP_CLEANUP_FAILED);
  }

  @Test
  @DisplayName("ディスクの空きが 10 GB 未満。ちょうど 10 GB は警告なし")
  void lowDisk() {
    assertThat(StatusRules.MIN_FREE_BYTES).isEqualTo(10L * 1024 * 1024 * 1024);
    assertThat(warnings(healthy().withUsableSpace(StatusRules.MIN_FREE_BYTES - 1)))
        .containsExactly(Warning.LOW_DISK);
    assertThat(warnings(healthy().withUsableSpace(StatusRules.MIN_FREE_BYTES))).isEmpty();
  }

  @Test
  @DisplayName("backups と ledger の権限が広すぎる。0700、0600 は良く、グループやほかの人の権限があれば警告。分からなければ警告しない")
  void permissions() {
    assertThat(warnings(healthy().withBackupsMode(0755)))
        .containsExactly(Warning.PERMISSIONS_TOO_WIDE);
    assertThat(warnings(healthy().withLedgerMode(0750)))
        .containsExactly(Warning.PERMISSIONS_TOO_WIDE);
    assertThat(warnings(healthy().withBackupsMode(0644)))
        .containsExactly(Warning.PERMISSIONS_TOO_WIDE);
    assertThat(warnings(healthy().withBackupsMode(0600))).isEmpty();
    assertThat(warnings(healthy().withBackupsMode(-1).withLedgerMode(-1))).isEmpty();
    // 両方広くても、警告は 1 回だけ。
    assertThat(warnings(healthy().withBackupsMode(0777).withLedgerMode(0777)))
        .containsExactly(Warning.PERMISSIONS_TOO_WIDE);
  }

  @Test
  @DisplayName("1 日 1 回の処理が、最後の始まりから 36 時間以上動いていない。まだ一度も動いていなければ警告しない")
  void dailyRunNotRunning() {
    var almost = healthy().withLastDailyStartedAt(NOW.minus(Duration.ofHours(36)).plusSeconds(1));
    var exactly = healthy().withLastDailyStartedAt(NOW.minus(Duration.ofHours(36)));
    var never = healthy().withLastDailyStartedAt(null);

    assertThat(warnings(almost)).isEmpty();
    assertThat(warnings(exactly)).containsExactly(Warning.DAILY_NOT_RUNNING);
    assertThat(warnings(never)).isEmpty();
  }

  @Test
  @DisplayName("期限が過ぎた受注が残っている、壊れた求めがある、印がないまま休止している")
  void otherWarnings() {
    assertThat(warnings(healthy().withExpiredOrdersRemain(true)))
        .containsExactly(Warning.EXPIRED_ORDERS_REMAIN);
    assertThat(warnings(healthy().withCorruptRequests(1))).containsExactly(Warning.CORRUPT_REQUEST);
    assertThat(warnings(healthy().withSuspendedWithoutMarker(true)))
        .containsExactly(Warning.SUSPENDED_WITHOUT_MARKER);
  }

  @Test
  @DisplayName("文言は固定で日本語。10 の警告がそろい、順に並ぶ")
  void textsAreFixed() {
    assertThat(Warning.values()).hasSize(10);
    assertThat(Warning.BACKUP_STALE.text()).isEqualTo("控えを 2 日以上作れていません。");
    assertThat(Warning.LEDGER_NOT_WRITABLE.text()).isEqualTo("求めの記録を書けません。");
    assertThat(Warning.STALLED_REQUEST.text()).isEqualTo("止まっている求めがあります。");
    assertThat(Warning.BACKUP_CLEANUP_FAILED.text()).isEqualTo("控えを消せていません。");
    assertThat(Warning.LOW_DISK.text()).isEqualTo("ディスクの空きが少なくなっています。");
    assertThat(Warning.PERMISSIONS_TOO_WIDE.text()).isEqualTo("backups か ledger の権限が広すぎます。");
    assertThat(Warning.DAILY_NOT_RUNNING.text()).isEqualTo("1 日 1 回の処理が動いていません。");
    assertThat(Warning.EXPIRED_ORDERS_REMAIN.text()).isEqualTo("期限が過ぎた受注が残っています。");
    assertThat(Warning.CORRUPT_REQUEST.text()).isEqualTo("壊れた求めがあります。");
    assertThat(Warning.SUSPENDED_WITHOUT_MARKER.text()).isEqualTo("印がないまま休止しています。");
    var all =
        healthy()
            .withLastBackupAt(null)
            .withLedgerWritable(false)
            .withOldestStalledAt(NOW.minus(Duration.ofDays(1)))
            .withBackupCleanupFailed(true)
            .withUsableSpace(0)
            .withBackupsMode(0777)
            .withLastDailyStartedAt(NOW.minus(Duration.ofDays(3)))
            .withExpiredOrdersRemain(true)
            .withCorruptRequests(2)
            .withSuspendedWithoutMarker(true);
    assertThat(warnings(all)).containsExactly(Warning.values());
  }
}
