package bouquet.privacy;

import bouquet.privacy.backup.BackupCatalog;
import bouquet.privacy.backup.BackupCleanup;
import bouquet.privacy.backup.BackupKind;
import bouquet.privacy.backup.BackupResult;
import bouquet.privacy.backup.BackupService;
import bouquet.privacy.backup.LockProof;
import bouquet.privacy.calculation.LedgerRetention;
import bouquet.shared.database.DatabaseProperties;
import bouquet.shared.database.DatabaseSettings;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** 1 日 1 回の処理の 6 つの段の実際の中身。 */
@Component
class DefaultDailySteps implements DailySteps {
  private static final ZoneId JAPAN = ZoneId.of("Asia/Tokyo");

  private final ErasureService erasure;
  private final Retention retention;
  private final ErasureStore store;
  private final BackupService backups;
  private final BackupCatalog catalog;
  private final BackupCleanup cleanup;
  private final ErasureLedger ledger;
  private final DatabaseProperties database;
  private final String backupPassword;
  private final Clock clock;

  DefaultDailySteps(
      ErasureService erasure,
      Retention retention,
      ErasureStore store,
      BackupService backups,
      BackupCatalog catalog,
      BackupCleanup cleanup,
      ErasureLedger ledger,
      DatabaseProperties database,
      @Value("${bouquet.database.backup-password:}") String backupPassword,
      Clock clock) {
    this.erasure = erasure;
    this.retention = retention;
    this.store = store;
    this.backups = backups;
    this.catalog = catalog;
    this.cleanup = cleanup;
    this.ledger = ledger;
    this.database = database;
    this.backupPassword = backupPassword;
    this.clock = clock;
  }

  private LocalDate today() {
    return LocalDate.ofInstant(clock.instant(), JAPAN);
  }

  @Override
  public int resumeRequests(boolean manual) {
    var resumed =
        manual ? erasure.resumeStalled(java.time.Duration.ofMinutes(2)) : erasure.resumeStalled();
    if (resumed.failed() > 0) {
      throw new IllegalStateException("続けられなかった求めが " + resumed.failed() + " 件あります。");
    }
    return resumed.succeeded();
  }

  @Override
  public int retention() {
    var counts = retention.run(today());
    return counts.orders() + counts.entries();
  }

  @Override
  public int purge() {
    return store.purgeExpired();
  }

  @Override
  public BackupStepResult backup(LockProof lock) {
    if (backupPassword.isBlank()) {
      return new BackupStepResult("failed", "no-password");
    }
    var credentials =
        new DatabaseSettings(database.settings().url(), DatabaseSettings.BACKUP, backupPassword);
    var result = backups.create(BackupKind.DAILY, credentials, lock, false);
    return switch (result) {
      case BackupResult.Created created -> new BackupStepResult("succeeded", "");
      case BackupResult.Skipped skipped -> new BackupStepResult("skipped", skipped.reason());
      case BackupResult.Failed failed -> new BackupStepResult("failed", failed.reason());
    };
  }

  @Override
  public int backupCleanup() {
    var result = cleanup.run(today());
    if (!result.failed().isEmpty()) {
      throw new IllegalStateException("消せなかった控えが " + result.failed().size() + " 件あります。");
    }
    return result.deleted().size();
  }

  @Override
  public int ledgerCleanup() {
    var kept = catalog.kept();
    var deleted = 0;
    for (var request : ledger.scan()) {
      var reading = request.reading();
      if (reading.progress() != null
          && LedgerRetention.mayDelete(reading.progress(), reading.finishedAt(), today(), kept)) {
        ledger.delete(request.requestId());
        deleted++;
      }
    }
    return deleted;
  }
}
