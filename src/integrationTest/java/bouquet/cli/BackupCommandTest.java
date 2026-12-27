package bouquet.cli;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.BouquetApplication;
import bouquet.privacy.backup.AdvisoryLock;
import bouquet.shared.database.ConnectionPools;
import bouquet.testing.TestDatabase;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@Tag("u8")
@DisplayName("手元の命令 backup と、命令用のつなぎ 3 本（NFR1.52、NFR2.33、NFR14.13、NFR3.50）")
class BackupCommandTest {
  @TempDir private Path directory;

  private final TestDatabase database = TestDatabase.migrated();

  private record Outcome(int status, String out, String err) {}

  private Outcome run(boolean withPassword, String... arguments) {
    var out = new ByteArrayOutputStream();
    var err = new ByteArrayOutputStream();
    var settings =
        new ArrayList<>(
            List.of(
                "bouquet.database.url=" + database.url(),
                "bouquet.database.app-password=" + database.app().password(),
                "bouquet.database.owner-password=" + database.owner().password(),
                "bouquet.log-directory=" + directory.resolve("logs"),
                "bouquet.backup.directory=" + directory.resolve("backups"),
                "bouquet.ledger.directory=" + directory.resolve("ledger")));
    if (withPassword) {
      settings.add("bouquet.database.backup-password=" + TestDatabase.BACKUP_PASSWORD);
    }
    var status =
        new CommandLine(
                BouquetApplication.class,
                settings,
                new PrintStream(out, true, StandardCharsets.UTF_8),
                new PrintStream(err, true, StandardCharsets.UTF_8))
            .run(arguments);
    return new Outcome(
        status, out.toString(StandardCharsets.UTF_8), err.toString(StandardCharsets.UTF_8));
  }

  @Test
  @DisplayName("命令用のつなぎは、最小の待機 0、3 本まで。名前は bouquet-command")
  void commandPoolHasThreeConnections() {
    try (var pool = ConnectionPools.command(database.app())) {
      assertThat(pool.getMaximumPoolSize()).isEqualTo(3);
      assertThat(pool.getMinimumIdle()).isZero();
      assertThat(pool.getPoolName()).isEqualTo("bouquet-command");
      assertThat(pool.getConnectionTimeout()).isEqualTo(5_000);
    }
  }

  @Test
  @DisplayName("控えを取る使い手のパスワードがなければ、名前だけを示して終わる")
  void needsTheBackupPassword() {
    var outcome = run(false, "backup");

    assertThat(outcome.status()).isEqualTo(1);
    assertThat(outcome.err()).contains("DB_BACKUP_PASSWORD");
    assertThat(outcome.out()).isEmpty();
  }

  @Test
  @DisplayName("ほかの処理がロックを持っていれば、案内して終了番号 1")
  void refusesWhileAnotherRuns() {
    try (var held = AdvisoryLock.tryAcquire(database.app()).orElseThrow()) {
      assertThat(held.isHeld()).isTrue();

      var outcome = run(true, "backup");

      assertThat(outcome.status()).isEqualTo(1);
      assertThat(outcome.err()).contains("ほかの処理が動いています。しばらくしてからもう一度行ってください。");
    }
  }

  @Test
  @DisplayName("restore-redo は、戻す途中の印がなければ休止のままにせず、確かめが終わっていないと案内して終了番号 1")
  void restoreRedoNeedsAMarker() {
    var outcome = run(true, "restore-redo");

    assertThat(outcome.status()).isEqualTo(1);
    assertThat(outcome.err()).contains("戻した後の確かめが終わっていません。", "./bouquet restore --continue");
    assertThat(outcome.out()).isEmpty();
  }

  @Test
  @DisplayName("rollback-check: 印も止まった求めもなければ戻せる（終了番号 0）")
  void rollbackCheckAllowsWhenNothingIsPending() {
    var outcome = run(true, "rollback-check");

    assertThat(outcome.status()).isZero();
    assertThat(outcome.out()).contains("前の版に戻せます。");
  }

  @Test
  @DisplayName("daily: 段ごとの結果を示す。控えを取れない（この PC に zstd がない）ときは、その段だけ失敗して終了番号 1")
  void dailyReportsEachStep() {
    var outcome = run(true, "daily");

    assertThat(outcome.err()).contains("resume-requests: 成功", "retention: 成功", "purge: 成功");
    assertThat(outcome.err()).contains("backup-cleanup: 成功", "ledger-cleanup: 成功");
    assertThat(outcome.status()).isIn(0, 1);
  }

  @Test
  @DisplayName("restore-import: 形の違う名前は断って何も変えない。知らない指定は使い方を示して終了番号 2")
  void restoreImportRefusesBadNamesAndOptions() {
    var refused = run(true, "restore-import", "../etc/passwd");

    assertThat(refused.status()).isEqualTo(1);
    assertThat(refused.err()).contains("戻しませんでした。何も変えていません。", "控えが見つからないか、読めません。");
    assertThat(run(true, "restore-import", "x.dump", "--force").status()).isEqualTo(2);
    assertThat(run(true, "restore-import").status()).isEqualTo(2);
  }

  @Test
  @DisplayName("知らない指定は使い方を示して終了番号 2")
  void unknownOptionIsWrongUsage() {
    var outcome = run(true, "backup", "--bogus");

    assertThat(outcome.status()).isEqualTo(2);
    assertThat(outcome.err()).contains("backup [--force | --kind upgrade]");
  }
}
