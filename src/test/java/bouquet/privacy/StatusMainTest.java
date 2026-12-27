package bouquet.privacy;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@Tag("u8")
@DisplayName("status の軽い主クラス（NFR10.39、NFR10.40、NFR15.10）")
class StatusMainTest {
  @TempDir Path directory;

  private String out;

  private int run(Path ledger, Path backups) {
    var buffer = new ByteArrayOutputStream();
    var status =
        StatusMain.run(
            ledger,
            backups,
            "jdbc:postgresql://127.0.0.1:1/bouquet",
            "x",
            new PrintStream(buffer, true, StandardCharsets.UTF_8));
    out = buffer.toString(StandardCharsets.UTF_8);
    return status;
  }

  private Path directoryWithMode(String name, String mode) throws IOException {
    var path = directory.resolve(name);
    Files.createDirectories(
        path, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString(mode)));
    return path;
  }

  @Test
  @DisplayName("保存場所が使えなくても、読めた分の警告と理由を示し、5 秒以内に終わる。終了番号 1")
  void reportsWhatItCanReadWhenTheDatabaseIsDown() throws IOException {
    var ledger = directoryWithMode("ledger", "rwx------");
    Files.createDirectories(ledger.resolve("erasure"));
    var backups = directoryWithMode("backups", "rwx------");
    Files.writeString(backups.resolve("bouquet-20261226-020000.dump"), "x");
    var started = System.nanoTime();

    var status = run(ledger, backups);

    assertThat(System.nanoTime() - started).isLessThan(5_000_000_000L);
    assertThat(status).isEqualTo(1);
    assertThat(out).contains("保存場所に問い合わせられませんでした。");
    assertThat(out).doesNotContain("控えを 2 日以上作れていません。", "求めの記録を書けません。");
    assertThat(out).doesNotContain("password", "x@");
  }

  @Test
  @DisplayName("控えがない、権限が広い、求めの記録を書けない: それぞれの警告が出る")
  void warnsAboutMissingBackupsWideModesAndUnwritableLedger() throws IOException {
    var ledger = directoryWithMode("ledger", "rwxr-xr-x");
    var backups = directoryWithMode("backups", "rwxrwxrwx");

    run(ledger, backups);

    assertThat(out).contains("控えを 2 日以上作れていません。", "backups か ledger の権限が広すぎます。");
    assertThat(out).contains("求めの記録を書けません。");
  }

  @Test
  @DisplayName("止まっている求めと、壊れた求めを数える")
  void warnsAboutStalledAndCorruptRequests() throws IOException {
    var ledger = directoryWithMode("ledger", "rwx------");
    var erasure = Files.createDirectories(ledger.resolve("erasure"));
    var stalled = ErasureLedger.newRequestId();
    var files = new LedgerFiles(new DiskLedgerIo(), ledger.toString());
    for (var step :
        java.util.List.of(
            bouquet.privacy.calculation.ErasureProgress.CHECKING,
            bouquet.privacy.calculation.ErasureProgress.EXECUTING)) {
      new ErasureLedger(files)
          .write(
              stalled,
              "0123456789abcdef0123456789abcdef",
              step,
              java.time.LocalDate.of(2026, 1, 1),
              java.time.Instant.parse("2026-01-01T00:00:00Z"),
              java.util.Optional.empty());
    }
    Files.setLastModifiedTime(
        erasure.resolve(stalled + ".jsonl"),
        java.nio.file.attribute.FileTime.from(java.time.Instant.parse("2026-01-01T00:00:00Z")));
    Files.writeString(
        erasure.resolve(ErasureLedger.newRequestId() + ".jsonl"), "not json\nnot json\n");
    var backups = directoryWithMode("backups", "rwx------");

    run(ledger, backups);

    assertThat(out).contains("止まっている求めがあります。", "壊れた求めがあります。");
  }
}
