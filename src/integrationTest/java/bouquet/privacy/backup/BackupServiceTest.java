package bouquet.privacy.backup;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.shared.database.DatabaseSettings;
import bouquet.testing.ContainerToolRunner;
import bouquet.testing.Fixtures;
import bouquet.testing.TestDatabase;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@Tag("u8")
@DisplayName("控えの作成（BR49.1。NFR9.14 から NFR9.16、NFR9.22、NFR4.16、NFR3.51、NFR10.37）")
class BackupServiceTest {
  private static final Instant NOW = Instant.parse("2026-12-26T17:30:00Z");
  private static final LockProof HELD = () -> true;

  @TempDir private Path directory;

  private final TestDatabase database = TestDatabase.migrated();
  private ContainerToolRunner runner;
  private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);

  @BeforeEach
  void prepare() {
    runner = new ContainerToolRunner(database.container().getContainerId());
    var owner = database.asOwner();
    Fixtures.item(owner, "I1", 5);
    owner
        .sql(
            "INSERT INTO stock_lot (lot_id, item_code, arrival_date, expiry_date,"
                + " received_quantity, remaining_quantity, origin) VALUES"
                + " ('L1', 'I1', '2026-12-20', '2026-12-30', 10, 7, 'initial'),"
                + " ('L2', 'I1', '2026-12-21', '2026-12-31', 5, 0, 'initial')")
        .update();
    owner
        .sql(
            "INSERT INTO customer (customer_id, name, email, password_proof, created_at)"
                + " VALUES ('0123456789abcdef0123456789abcdef','山田太郎', 'taro-yamada@example.com', 'なし', now())")
        .update();
  }

  private BackupService service() {
    return service(Duration.ofMinutes(10), () -> Long.MAX_VALUE);
  }

  private BackupService service(Duration timeout, java.util.function.LongSupplier free) {
    return new BackupService(runner, clock, directory, "test-1.0", timeout, free);
  }

  private DatabaseSettings backupUser() {
    var base = database.app();
    return new DatabaseSettings(base.url(), DatabaseSettings.BACKUP, TestDatabase.BACKUP_PASSWORD);
  }

  private DatabaseSettings ownerUser() {
    return database.owner();
  }

  private List<String> names() throws IOException {
    try (Stream<Path> files = Files.list(directory)) {
      return files.map(file -> file.getFileName().toString()).sorted().toList();
    }
  }

  private static BackupManifest manifestOf(BackupResult result) {
    return ((BackupResult.Created) result).manifest();
  }

  @Test
  @DisplayName("控えと一覧を作る。名前は日本時間、0600、書きかけが残らない。一覧は同じ時点の件数と本数")
  void createsBackupAndManifest() throws IOException {
    var result = service().create(BackupKind.DAILY, backupUser(), HELD, false);

    var manifest = manifestOf(result);
    assertThat(manifest.name()).isEqualTo("bouquet-20261227-023000.dump");
    assertThat(names())
        .containsExactly("bouquet-20261227-023000.dump", "bouquet-20261227-023000.dump.json");
    assertThat(manifest.kind()).isEqualTo("daily");
    assertThat(manifest.createdOn()).isEqualTo("2026-12-27");
    assertThat(manifest.schemaVersion()).isEqualTo(8);
    assertThat(manifest.stockLotCount()).isEqualTo(2);
    assertThat(manifest.stockRemainingTotal()).isEqualTo(7);
    assertThat(manifest.orderCount()).isZero();
    assertThat(manifest.purchaseOrderCount()).isZero();
    assertThat(manifest.checksum()).matches("sha256:[0-9a-f]{64}");
    assertThat(manifest.sizeBytes())
        .isEqualTo(Files.size(directory.resolve("bouquet-20261227-023000.dump")));
    for (var name : names()) {
      assertThat(
              PosixFilePermissions.toString(Files.getPosixFilePermissions(directory.resolve(name))))
          .isEqualTo("rw-------");
    }
    var json = Files.readString(directory.resolve("bouquet-20261227-023000.dump.json"));
    assertThat(BackupManifest.parse(json)).contains(manifest);
    assertThat(json).doesNotContain("山田", "taro-yamada", "example.com");
  }

  @Test
  @DisplayName("daily と manual は bouquet_backup、upgrade と before-restore は持ち主。パスワードは環境の値だけで、引数にない")
  void usesRoleByKind() {
    service().create(BackupKind.DAILY, backupUser(), HELD, false);
    service().create(BackupKind.UPGRADE, ownerUser(), HELD, true);

    var dumps = runner.calls().stream().filter(call -> call.command().contains("pg_dump")).toList();
    assertThat(dumps).hasSize(2);
    assertThat(dumps.get(0).environment()).containsEntry("PGUSER", "bouquet_backup");
    assertThat(dumps.get(1).environment()).containsEntry("PGUSER", "bouquet_owner");
    for (var call : runner.calls()) {
      assertThat(call.command()).noneMatch(part -> part.contains(TestDatabase.BACKUP_PASSWORD));
      assertThat(call.command()).doesNotContain("sh", "bash");
    }
    assertThat(dumps).allSatisfy(call -> assertThat(call.environment()).containsKey("PGPASSWORD"));
    assertThat(dumps.get(0).command())
        .containsSubsequence("nice", "-n", "10", "pg_dump")
        .contains("--format=custom", "--compress=zstd:1");
  }

  @Test
  @DisplayName("書いている間の変更は、控えにも一覧にも入らない（時点の印）")
  void changesWhileDumpingAreNotIncluded() throws Exception {
    runner.before(call -> {
      if (call.command().contains("pg_dump")) {
        database
            .asOwner()
            .sql(
                "INSERT INTO stock_lot (lot_id, item_code, arrival_date, expiry_date,"
                    + " received_quantity, remaining_quantity, origin) VALUES"
                    + " ('LATE', 'I1', '2026-12-22', '2026-12-31', 3, 3, 'initial')")
            .update();
      }
    });

    var manifest = manifestOf(service().create(BackupKind.DAILY, backupUser(), HELD, false));

    assertThat(manifest.stockLotCount()).isEqualTo(2);
    var out = directory.resolve("scan.txt");
    var scan =
        runner.run(
            new ToolCall(
                List.of("pg_restore", "--data-only", "--table=stock_lot", "--file=-"),
                java.util.Map.of(),
                Duration.ofMinutes(1),
                out,
                directory.resolve(manifest.name())));
    assertThat(scan.succeeded()).isTrue();
    assertThat(Files.readString(out)).contains("L1", "L2").doesNotContain("LATE");
    Files.delete(out);
  }

  @Test
  @DisplayName("同じ日に daily があれば作らない。--force なら作り、同じ秒の名前には通し番号が付く")
  void skipsSecondDailyOfTheDay() throws IOException {
    service().create(BackupKind.DAILY, backupUser(), HELD, false);

    var again = service().create(BackupKind.DAILY, backupUser(), HELD, false);
    assertThat(again).isInstanceOf(BackupResult.Skipped.class);
    assertThat(names()).hasSize(2);

    var forced = manifestOf(service().create(BackupKind.DAILY, backupUser(), HELD, true));
    assertThat(forced.name()).isEqualTo("bouquet-20261227-023000-1.dump");
    var manual = manifestOf(service().create(BackupKind.MANUAL, backupUser(), HELD, false));
    assertThat(manual.name()).isEqualTo("bouquet-20261227-023000-2.dump");
  }

  @Test
  @DisplayName("ロックを持っていなければ作らない")
  void needsTheLock() throws IOException {
    var result = service().create(BackupKind.DAILY, backupUser(), () -> false, false);

    assertThat(result).isEqualTo(new BackupResult.Failed("no-lock"));
    assertThat(names()).isEmpty();
    assertThat(runner.calls()).isEmpty();
  }

  @Test
  @DisplayName("空きが足りなければ作らず、何も残さない（no-space）")
  void failsWhenNoSpace() throws IOException {
    var result =
        service(Duration.ofMinutes(10), () -> 1L)
            .create(BackupKind.DAILY, backupUser(), HELD, false);

    assertThat(result).isEqualTo(new BackupResult.Failed("no-space"));
    assertThat(names()).isEmpty();
    assertThat(runner.calls()).isEmpty();
  }

  @Test
  @DisplayName("保存場所につながらなければ、何も作らない（db-unreachable）")
  void failsWhenDatabaseUnreachable() throws IOException {
    var wrong = new DatabaseSettings(backupUser().url(), DatabaseSettings.BACKUP, "0".repeat(48));

    var result = service().create(BackupKind.DAILY, wrong, HELD, false);

    assertThat(result).isEqualTo(new BackupResult.Failed("db-unreachable"));
    assertThat(names()).isEmpty();
  }

  @Test
  @DisplayName("pg_dump が失敗したら、書きかけを消す（dump-failed）。標準エラーは記録の種類だけ")
  void cleansUpWhenDumpFails() throws IOException {
    runner.failing("pg_dump", "pg_dump: error: something about 山田太郎");

    var result = service().create(BackupKind.DAILY, backupUser(), HELD, false);

    assertThat(result).isEqualTo(new BackupResult.Failed("dump-failed"));
    assertThat(names()).isEmpty();
  }

  @Test
  @DisplayName("目次が読めなければ、書きかけを消す（unreadable）")
  void cleansUpWhenListFails() throws IOException {
    runner.failing("pg_restore", "pg_restore: error: could not read");

    var result = service().create(BackupKind.DAILY, backupUser(), HELD, false);

    assertThat(result).isEqualTo(new BackupResult.Failed("unreadable"));
    assertThat(names()).isEmpty();
  }

  @Test
  @DisplayName("10 分の上限で止めたら、書きかけを消す（timeout）")
  void cleansUpOnTimeout() throws IOException {
    runner.timingOut("pg_dump");

    var result = service().create(BackupKind.DAILY, backupUser(), HELD, false);

    assertThat(result).isEqualTo(new BackupResult.Failed("timeout"));
    assertThat(names()).isEmpty();
  }

  @Test
  @DisplayName("一覧を書けなければ、書きかけを消す（manifest-failed）")
  void cleansUpWhenManifestCannotBeWritten() throws IOException {
    Files.createDirectory(directory.resolve("bouquet-20261227-023000.dump.json.tmp"));

    var result = service().create(BackupKind.DAILY, backupUser(), HELD, false);

    assertThat(result).isEqualTo(new BackupResult.Failed("manifest-failed"));
    assertThat(names()).containsExactly("bouquet-20261227-023000.dump.json.tmp");
  }

  @Test
  @DisplayName("目次の出力の終わりが遅れて届いても、正しい控えを失敗と見ない")
  void lateListOutputIsNotAFailure() {
    runner.delaying("pg_restore", Duration.ofSeconds(2));

    var result = service().create(BackupKind.DAILY, backupUser(), HELD, false);

    assertThat(result).isInstanceOf(BackupResult.Created.class);
  }

  @Test
  @DisplayName("孤立した一覧と、1 時間以上前の書きかけは消す。新しい書きかけは残す。一覧にも出ない")
  void removesLeftovers() throws IOException {
    Files.writeString(directory.resolve("bouquet-20261201-010101.dump.json"), "{}");
    var oldPartial =
        Files.writeString(directory.resolve("bouquet-20261201-010101.dump.partial"), "x");
    Files.setLastModifiedTime(oldPartial, FileTime.from(NOW.minus(Duration.ofHours(2))));
    var freshPartial =
        Files.writeString(directory.resolve("bouquet-20261226-235959.dump.partial"), "x");
    Files.setLastModifiedTime(freshPartial, FileTime.from(NOW.minus(Duration.ofMinutes(5))));

    service().create(BackupKind.DAILY, backupUser(), HELD, false);

    assertThat(names())
        .containsExactlyInAnyOrder(
            "bouquet-20261226-235959.dump.partial",
            "bouquet-20261227-023000.dump",
            "bouquet-20261227-023000.dump.json");
  }
}
