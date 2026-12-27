package bouquet.privacy.calculation;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** status が示す警告 10 の閾値（NFR10.39、NFR10.40）。測ることと読むことは呼ぶ側が行い、ここは判定だけを持つ。 */
public final class StatusRules {
  /** ディスクの空きの下限（10 GB）。 */
  public static final long MIN_FREE_BYTES = 10L * 1024 * 1024 * 1024;

  private static final Duration BACKUP_STALE_AFTER = Duration.ofDays(2);
  private static final Duration STALLED_AFTER = Duration.ofHours(1);
  private static final Duration DAILY_STALE_AFTER = Duration.ofHours(36);
  private static final int GROUP_AND_OTHER = 0077;

  /** 警告。並びは、画面と status が示す順。 */
  public enum Warning {
    BACKUP_STALE("控えを 2 日以上作れていません。"),
    LEDGER_NOT_WRITABLE("求めの記録を書けません。"),
    STALLED_REQUEST("止まっている求めがあります。"),
    BACKUP_CLEANUP_FAILED("控えを消せていません。"),
    LOW_DISK("ディスクの空きが少なくなっています。"),
    PERMISSIONS_TOO_WIDE("backups か ledger の権限が広すぎます。"),
    DAILY_NOT_RUNNING("1 日 1 回の処理が動いていません。"),
    EXPIRED_ORDERS_REMAIN("期限が過ぎた受注が残っています。"),
    CORRUPT_REQUEST("壊れた求めがあります。"),
    SUSPENDED_WITHOUT_MARKER("印がないまま休止しています。");

    private final String text;

    Warning(String text) {
      this.text = text;
    }

    /** 固定の文言。個人情報と、ファイルの名前は含めない。 */
    public String text() {
      return text;
    }
  }

  /**
   * 測った値。
   *
   * @param lastBackupAt 最後に控えを作った時刻。1 つもなければ null
   * @param oldestStalledAt 止まっている求めのうち、いちばん古い進み具合の時刻。なければ null
   * @param backupsMode backups の権限（8 進数）。分からなければ -1
   * @param ledgerMode ledger の権限。分からなければ -1
   * @param lastDailyStartedAt 1 日 1 回の処理の最後の始まり。一度もなければ null
   */
  public record Input(
      Instant now,
      @Nullable Instant lastBackupAt,
      boolean ledgerWritable,
      @Nullable Instant oldestStalledAt,
      boolean backupCleanupFailed,
      boolean expiredBackupRemains,
      long usableSpaceBytes,
      int backupsMode,
      int ledgerMode,
      @Nullable Instant lastDailyStartedAt,
      boolean expiredOrdersRemain,
      int corruptRequests,
      boolean suspendedWithoutMarker) {

    public Input withLastBackupAt(@Nullable Instant value) {
      return new Input(
          now,
          value,
          ledgerWritable,
          oldestStalledAt,
          backupCleanupFailed,
          expiredBackupRemains,
          usableSpaceBytes,
          backupsMode,
          ledgerMode,
          lastDailyStartedAt,
          expiredOrdersRemain,
          corruptRequests,
          suspendedWithoutMarker);
    }

    public Input withLedgerWritable(boolean value) {
      return new Input(
          now,
          lastBackupAt,
          value,
          oldestStalledAt,
          backupCleanupFailed,
          expiredBackupRemains,
          usableSpaceBytes,
          backupsMode,
          ledgerMode,
          lastDailyStartedAt,
          expiredOrdersRemain,
          corruptRequests,
          suspendedWithoutMarker);
    }

    public Input withOldestStalledAt(@Nullable Instant value) {
      return new Input(
          now,
          lastBackupAt,
          ledgerWritable,
          value,
          backupCleanupFailed,
          expiredBackupRemains,
          usableSpaceBytes,
          backupsMode,
          ledgerMode,
          lastDailyStartedAt,
          expiredOrdersRemain,
          corruptRequests,
          suspendedWithoutMarker);
    }

    public Input withBackupCleanupFailed(boolean value) {
      return new Input(
          now,
          lastBackupAt,
          ledgerWritable,
          oldestStalledAt,
          value,
          expiredBackupRemains,
          usableSpaceBytes,
          backupsMode,
          ledgerMode,
          lastDailyStartedAt,
          expiredOrdersRemain,
          corruptRequests,
          suspendedWithoutMarker);
    }

    public Input withExpiredBackupRemains(boolean value) {
      return new Input(
          now,
          lastBackupAt,
          ledgerWritable,
          oldestStalledAt,
          backupCleanupFailed,
          value,
          usableSpaceBytes,
          backupsMode,
          ledgerMode,
          lastDailyStartedAt,
          expiredOrdersRemain,
          corruptRequests,
          suspendedWithoutMarker);
    }

    public Input withUsableSpace(long value) {
      return new Input(
          now,
          lastBackupAt,
          ledgerWritable,
          oldestStalledAt,
          backupCleanupFailed,
          expiredBackupRemains,
          value,
          backupsMode,
          ledgerMode,
          lastDailyStartedAt,
          expiredOrdersRemain,
          corruptRequests,
          suspendedWithoutMarker);
    }

    public Input withBackupsMode(int value) {
      return new Input(
          now,
          lastBackupAt,
          ledgerWritable,
          oldestStalledAt,
          backupCleanupFailed,
          expiredBackupRemains,
          usableSpaceBytes,
          value,
          ledgerMode,
          lastDailyStartedAt,
          expiredOrdersRemain,
          corruptRequests,
          suspendedWithoutMarker);
    }

    public Input withLedgerMode(int value) {
      return new Input(
          now,
          lastBackupAt,
          ledgerWritable,
          oldestStalledAt,
          backupCleanupFailed,
          expiredBackupRemains,
          usableSpaceBytes,
          backupsMode,
          value,
          lastDailyStartedAt,
          expiredOrdersRemain,
          corruptRequests,
          suspendedWithoutMarker);
    }

    public Input withLastDailyStartedAt(@Nullable Instant value) {
      return new Input(
          now,
          lastBackupAt,
          ledgerWritable,
          oldestStalledAt,
          backupCleanupFailed,
          expiredBackupRemains,
          usableSpaceBytes,
          backupsMode,
          ledgerMode,
          value,
          expiredOrdersRemain,
          corruptRequests,
          suspendedWithoutMarker);
    }

    public Input withExpiredOrdersRemain(boolean value) {
      return new Input(
          now,
          lastBackupAt,
          ledgerWritable,
          oldestStalledAt,
          backupCleanupFailed,
          expiredBackupRemains,
          usableSpaceBytes,
          backupsMode,
          ledgerMode,
          lastDailyStartedAt,
          value,
          corruptRequests,
          suspendedWithoutMarker);
    }

    public Input withCorruptRequests(int value) {
      return new Input(
          now,
          lastBackupAt,
          ledgerWritable,
          oldestStalledAt,
          backupCleanupFailed,
          expiredBackupRemains,
          usableSpaceBytes,
          backupsMode,
          ledgerMode,
          lastDailyStartedAt,
          expiredOrdersRemain,
          value,
          suspendedWithoutMarker);
    }

    public Input withSuspendedWithoutMarker(boolean value) {
      return new Input(
          now,
          lastBackupAt,
          ledgerWritable,
          oldestStalledAt,
          backupCleanupFailed,
          expiredBackupRemains,
          usableSpaceBytes,
          backupsMode,
          ledgerMode,
          lastDailyStartedAt,
          expiredOrdersRemain,
          corruptRequests,
          value);
    }
  }

  private StatusRules() {}

  /** 出す警告を、{@link Warning} の並びで返す。 */
  public static List<Warning> warningsOf(Input input) {
    var warnings = new ArrayList<Warning>();
    if (olderThan(input.now(), input.lastBackupAt(), BACKUP_STALE_AFTER, true)) {
      warnings.add(Warning.BACKUP_STALE);
    }
    if (!input.ledgerWritable()) {
      warnings.add(Warning.LEDGER_NOT_WRITABLE);
    }
    if (olderThan(input.now(), input.oldestStalledAt(), STALLED_AFTER, false)) {
      warnings.add(Warning.STALLED_REQUEST);
    }
    if (input.backupCleanupFailed() || input.expiredBackupRemains()) {
      warnings.add(Warning.BACKUP_CLEANUP_FAILED);
    }
    if (input.usableSpaceBytes() < MIN_FREE_BYTES) {
      warnings.add(Warning.LOW_DISK);
    }
    if (tooWide(input.backupsMode()) || tooWide(input.ledgerMode())) {
      warnings.add(Warning.PERMISSIONS_TOO_WIDE);
    }
    if (olderThan(input.now(), input.lastDailyStartedAt(), DAILY_STALE_AFTER, false)) {
      warnings.add(Warning.DAILY_NOT_RUNNING);
    }
    if (input.expiredOrdersRemain()) {
      warnings.add(Warning.EXPIRED_ORDERS_REMAIN);
    }
    if (input.corruptRequests() > 0) {
      warnings.add(Warning.CORRUPT_REQUEST);
    }
    if (input.suspendedWithoutMarker()) {
      warnings.add(Warning.SUSPENDED_WITHOUT_MARKER);
    }
    return List.copyOf(warnings);
  }

  private static boolean olderThan(
      Instant now, @Nullable Instant then, Duration limit, boolean warnWhenMissing) {
    if (then == null) {
      return warnWhenMissing;
    }
    return Duration.between(then, now).compareTo(limit) >= 0;
  }

  private static boolean tooWide(int mode) {
    return mode >= 0 && (mode & GROUP_AND_OTHER) != 0;
  }
}
