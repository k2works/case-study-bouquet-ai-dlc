package bouquet.performance;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.privacy.backup.BackupKind;
import bouquet.privacy.backup.BackupResult;
import bouquet.privacy.backup.BackupService;
import bouquet.privacy.backup.RestoreTool;
import bouquet.shared.database.DatabaseSettings;
import bouquet.testing.ContainerToolRunner;
import bouquet.testing.TestDatabase;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * 控えを戻す取り込み（pg_restore）の所要時間（NFR1.55。Step 39）。受注 36,500 件の規模で、`-j 2` と `-j 3` を各 3 回。
 * 全体の手順（休止、安全の写し、確認、消し直し）の時間は docker の測定の節で別に見る。
 */
@Tag("u8")
@DisplayName("控えを戻す取り込みの所要時間（NFR1.55）")
class PrivacyRestorePerformance {
  private static final LocalDate TODAY = LocalDate.of(2026, 4, 1);

  @Test
  @DisplayName("受注 36,500 件の控えの取り込みは、-j 2 と -j 3 の各 3 回とも 1 時間以内（目標 30 分）")
  void restoreIsWithinOneHour() throws IOException, InterruptedException {
    var database = TestDatabase.durable();
    var measurements = new Measurements();
    try {
      try (var app =
          bouquet.testing.TestApp.withoutWeb(
              database.app(), new bouquet.testing.TestClock("2026-04-01T00:15:00Z"))) {
        bouquet.testing.Staff.createSatoWithPassword(app);
      }
      var owner = database.asOwner();
      ScaleData.insert(owner, TODAY);
      PrivacyScaleData.insert(owner, TODAY);
      measurements.note(
          "負荷平均（測る前）: " + ManagementFactory.getOperatingSystemMXBean().getSystemLoadAverage());
      var backups = Files.createTempDirectory(Path.of("build"), "perf-u8x-backups");
      var runner = new ContainerToolRunner(database.container().getContainerId());
      var service =
          new BackupService(
              runner,
              Clock.systemUTC(),
              backups,
              "perf",
              Duration.ofMinutes(10),
              () -> Long.MAX_VALUE);
      var backupUser =
          new DatabaseSettings(
              database.app().url(), DatabaseSettings.BACKUP, TestDatabase.BACKUP_PASSWORD);
      var result = service.create(BackupKind.MANUAL, backupUser, () -> true, true);
      assertThat(result).isInstanceOf(BackupResult.Created.class);
      var manifest = ((BackupResult.Created) result).manifest();
      var dump = backups.resolve(manifest.name());
      measurements.note("控え: " + manifest.sizeBytes() + " バイト、受注 " + manifest.orderCount() + " 件");
      var tool = new RestoreTool(runner);
      for (var jobs : new int[] {2, 3}) {
        for (var round = 1; round <= 3; round++) {
          var started = System.nanoTime();
          var done = tool.restore(database.owner(), dump, jobs, Duration.ofMinutes(60));
          var taken = Duration.ofNanos(System.nanoTime() - started);
          measurements.note(
              "-j %d の %d 回目: %d ミリ秒（終了 %s）"
                  .formatted(jobs, round, taken.toMillis(), done.exitCode()));
          assertThat(done.exitCode()).isZero();
          assertThat(taken).isLessThanOrEqualTo(Duration.ofMinutes(60));
        }
      }
      var restored = owner.sql("SELECT count(*) FROM shop_order").query(Integer.class).single();
      assertThat(restored).isEqualTo(manifest.orderCount());
    } finally {
      measurements.write(
          Path.of("build/reports/performance/u8-restore.md"),
          "U8 の控えの取り込みの所要時間",
          PrivacyScaleData.ADDED);
      database.container().stop();
    }
  }
}
