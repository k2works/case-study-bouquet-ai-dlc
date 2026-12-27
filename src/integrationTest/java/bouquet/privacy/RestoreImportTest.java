package bouquet.privacy;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.privacy.backup.BackupCatalog;
import bouquet.privacy.backup.BackupKind;
import bouquet.privacy.backup.BackupResult;
import bouquet.privacy.backup.BackupService;
import bouquet.privacy.backup.LockProof;
import bouquet.privacy.backup.RestoreTool;
import bouquet.privacy.calculation.RestoreGuards;
import bouquet.shared.database.DatabaseSettings;
import bouquet.testing.ContainerToolRunner;
import bouquet.testing.TestDatabase;
import java.io.IOException;
import java.nio.file.Files;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u8")
@DisplayName("控えの取り込み（BR49.3、BR49.6。NFR9.19、NFR7.50、NFR10.38）")
class RestoreImportTest {
  private static final LockProof HELD = () -> true;
  private static PrivacyCase privacy;

  private ContainerToolRunner runner;
  private Clock clock;

  @BeforeAll
  static void start() {
    privacy = new PrivacyCase();
  }

  @AfterAll
  static void stop() {
    privacy.close();
  }

  @BeforeEach
  void prepare() throws IOException {
    privacy.clear();
    clearBackups();
    privacy.app.get(LedgerFiles.class).ensureDirectories();
    privacy.owner().sql("DELETE FROM stock_lot").update();
    runner = new ContainerToolRunner(privacy.database.container().getContainerId());
    clock = Clock.fixed(Instant.parse(PrivacyCase.NOW), ZoneOffset.UTC);
    privacy.app.get(RestoreMarkerStore.class).clear();
  }

  private void clearBackups() throws IOException {
    var directory = privacy.backupDirectory();
    if (Files.isDirectory(directory)) {
      try (Stream<java.nio.file.Path> files = Files.walk(directory)) {
        for (var path : files.sorted(Comparator.reverseOrder()).toList()) {
          if (!path.equals(directory)) {
            Files.delete(path);
          }
        }
      }
    }
  }

  private BackupService backups() {
    return new BackupService(
        runner,
        clock,
        privacy.backupDirectory(),
        "test-1.0",
        Duration.ofMinutes(10),
        () -> Long.MAX_VALUE);
  }

  private DatabaseSettings backupUser() {
    var base = privacy.database.app();
    return new DatabaseSettings(base.url(), DatabaseSettings.BACKUP, TestDatabase.BACKUP_PASSWORD);
  }

  private RestoreImport importer(Clock when) {
    return new RestoreImport(
        privacy.app.get(BackupCatalog.class),
        backups(),
        new RestoreTool(runner),
        privacy.app.get(RestoreMarkerStore.class),
        privacy.app.get(LedgerFiles.class),
        privacy.app.get(ErasureLedger.class),
        when,
        TestDatabase.BACKUP_PASSWORD,
        Duration.ofMinutes(5));
  }

  private String takeBackup() {
    var result = backups().create(BackupKind.MANUAL, backupUser(), HELD, true);
    return ((BackupResult.Created) result).manifest().name();
  }

  private void lot(String id, int remaining) {
    privacy
        .owner()
        .sql(
            "INSERT INTO stock_lot (lot_id, item_code, arrival_date, expiry_date,"
                + " received_quantity, remaining_quantity, origin) VALUES"
                + " (:id, 'BA001', '2026-12-20', '2026-12-30', 10, :remaining, 'initial')")
        .param("id", id)
        .param("remaining", remaining)
        .update();
  }

  private long lots() {
    return privacy.count("SELECT count(*) FROM stock_lot");
  }

  private List<String> dumps() throws IOException {
    try (Stream<java.nio.file.Path> files = Files.list(privacy.backupDirectory())) {
      return files
          .map(file -> file.getFileName().toString())
          .filter(name -> name.endsWith(".dump"))
          .sorted()
          .toList();
    }
  }

  private RestoreMarker marker() {
    return privacy.app.get(RestoreMarkerStore.class).read().marker().orElseThrow();
  }

  @Test
  @DisplayName("戻す: 控えの時点に戻り、戻す前の写しを取り、印は redoing で、控えの名前と連番の値が残る")
  void restoresTheBackup() throws IOException {
    lot("L1", 7);
    var name = takeBackup();
    lot("L2", 3);
    assertThat(lots()).isEqualTo(2);
    privacy.owner().sql("SELECT setval('order_number_seq', 321, true)").query(Long.class).single();

    var report = importer(clock).run(name, RestoreGuards.Options.NONE, privacy.database.owner());

    assertThat(report.refusals()).isEmpty();
    assertThat(report.failure()).isEmpty();
    assertThat(report.succeeded()).isTrue();
    assertThat(lots()).isEqualTo(1);
    var marker = marker();
    assertThat(marker.stage()).isEqualTo(RestoreMarker.REDOING);
    assertThat(marker.backupName()).isEqualTo(name);
    assertThat(marker.orderNumberFloor()).isEqualTo(321);
    assertThat(marker.safetyCopyName()).isNotNull().isNotEqualTo(name);
    assertThat(dumps()).contains(name, marker.safetyCopyName());
    assertThat(marker.restoreId()).matches("[0-9a-f]{32}");
  }

  @Test
  @DisplayName("断りは何も変えない: 形の違う名前、ない控え、新しすぎる版、古すぎる控え、求めの記録がない、写しを取れない")
  void refusesWithoutChangingAnything() throws IOException {
    lot("L1", 7);
    var name = takeBackup();
    lot("L2", 3);
    var importer = importer(clock);

    for (var bad : List.of("../etc/passwd", "/etc/passwd", "bouquet-20260101-000000.dump", "x")) {
      var report = importer.run(bad, RestoreGuards.Options.NONE, privacy.database.owner());
      assertThat(report.succeeded()).as(bad).isFalse();
      assertThat(report.refusals()).as(bad).contains(RestoreGuards.Refusal.BACKUP_UNUSABLE.text());
    }
    var json = privacy.backupDirectory().resolve(name + ".json");
    Files.writeString(
        json, Files.readString(json).replace("\"schemaVersion\":8", "\"schemaVersion\":99"));
    var tooNew = importer.run(name, RestoreGuards.Options.NONE, privacy.database.owner());
    assertThat(tooNew.refusals()).contains(RestoreGuards.Refusal.SCHEMA_TOO_NEW.text());
    Files.writeString(
        json, Files.readString(json).replace("\"schemaVersion\":99", "\"schemaVersion\":8"));

    var later = Clock.fixed(Instant.parse("2027-02-20T00:00:00Z"), ZoneOffset.UTC);
    var old = importer(later).run(name, RestoreGuards.Options.NONE, privacy.database.owner());
    assertThat(old.refusals()).contains(RestoreGuards.Refusal.TOO_OLD.text());

    deleteTree(privacy.ledgerDirectory.resolve("erasure"));
    var noLedger = importer.run(name, RestoreGuards.Options.NONE, privacy.database.owner());
    assertThat(noLedger.refusals()).contains(RestoreGuards.Refusal.LEDGER_MISSING.text());

    assertThat(lots()).isEqualTo(2);
    assertThat(privacy.app.get(RestoreMarkerStore.class).read().marker()).isEmpty();
  }

  @Test
  @DisplayName("指定 3 つは断りを通し、警告に残る（--allow-old-backup、--without-erasure-records）")
  void optionsPassRefusalsAndAreRecorded() throws IOException {
    lot("L1", 7);
    var name = takeBackup();
    lot("L2", 3);
    deleteTree(privacy.ledgerDirectory.resolve("erasure"));
    var later = Clock.fixed(Instant.parse("2027-02-20T00:00:00Z"), ZoneOffset.UTC);

    var report =
        importer(later)
            .run(name, new RestoreGuards.Options(true, true, false), privacy.database.owner());

    assertThat(report.succeeded()).isTrue();
    assertThat(String.join("\n", report.warnings()))
        .contains("--allow-old-backup", "--without-erasure-records");
    assertThat(marker().accepted()).isEqualTo("allow-old-backup,without-erasure-records");
    assertThat(marker().ledgerMissingAccepted()).isTrue();
    assertThat(lots()).isEqualTo(1);
  }

  @Test
  @DisplayName("--skip-safety-copy は戻す前の写しを取らず、警告に残る")
  void skipSafetyCopy() throws IOException {
    lot("L1", 7);
    var name = takeBackup();

    var report =
        importer(clock)
            .run(name, new RestoreGuards.Options(false, false, true), privacy.database.owner());

    assertThat(report.succeeded()).isTrue();
    assertThat(report.safetyCopyName()).isNull();
    assertThat(dumps()).containsExactly(name);
    assertThat(String.join("\n", report.warnings())).contains("--skip-safety-copy");
  }

  @Test
  @DisplayName("取り込みに失敗すると印は restoring のまま。同じ命令をもう一度行うと、写しを取り直さず取り込みからやり直す")
  void failedImportCanBeRepeatedWithoutANewSafetyCopy() throws IOException {
    lot("L1", 7);
    var name = takeBackup();
    lot("L2", 3);
    var failing = new ContainerToolRunner(privacy.database.container().getContainerId());
    failing.failing("pg_restore", "boom");
    var first =
        new RestoreImport(
            privacy.app.get(BackupCatalog.class),
            backups(),
            new RestoreTool(failing),
            privacy.app.get(RestoreMarkerStore.class),
            privacy.app.get(LedgerFiles.class),
            privacy.app.get(ErasureLedger.class),
            clock,
            TestDatabase.BACKUP_PASSWORD,
            Duration.ofMinutes(5));

    var failed = first.run(name, RestoreGuards.Options.NONE, privacy.database.owner());

    assertThat(failed.succeeded()).isFalse();
    assertThat(failed.failure()).isEqualTo("restore-failed");
    assertThat(marker().stage()).isEqualTo(RestoreMarker.RESTORING);
    assertThat(lots()).isEqualTo(2);
    var copy = marker().safetyCopyName();
    assertThat(copy).isNotNull();
    var dumpsBefore = dumps();

    var again = importer(clock).run(name, RestoreGuards.Options.NONE, privacy.database.owner());

    assertThat(again.succeeded()).isTrue();
    assertThat(marker().stage()).isEqualTo(RestoreMarker.REDOING);
    assertThat(marker().safetyCopyName()).isEqualTo(copy);
    assertThat(dumps()).isEqualTo(dumpsBefore);
    assertThat(lots()).isEqualTo(1);
  }

  @Test
  @DisplayName("一覧のない控えは、警告つきで戻す（件数の確かめを省く）")
  void backupWithoutManifestRestoresWithWarning() throws IOException {
    lot("L1", 7);
    var name = takeBackup();
    Files.delete(privacy.backupDirectory().resolve(name + ".json"));

    var report = importer(clock).run(name, RestoreGuards.Options.NONE, privacy.database.owner());

    assertThat(report.succeeded()).isTrue();
    assertThat(String.join("\n", report.warnings())).contains("件数の一覧がない");
  }

  @Test
  @DisplayName("U8 より前の控え（V7 まで）を戻すと、履歴が 7 に戻り、V8 がもう一度動いて成功する")
  void restoringAVersion7BackupRunsVersion8Again() throws IOException {
    var old = TestDatabase.empty();
    TestDatabase.flywayTo(old.ownerDataSource(), "7").migrate();
    var oldRunner = new ContainerToolRunner(old.container().getContainerId());
    var oldBackups =
        new BackupService(
            oldRunner,
            clock,
            privacy.backupDirectory(),
            "test-1.0",
            Duration.ofMinutes(10),
            () -> Long.MAX_VALUE);
    var created = oldBackups.create(BackupKind.UPGRADE, old.owner(), HELD, true);
    var name = ((BackupResult.Created) created).manifest().name();
    assertThat(((BackupResult.Created) created).manifest().schemaVersion()).isEqualTo(7);
    new bouquet.shared.database.DatabaseMigration(
            old.ownerDataSource(), TestDatabase.BACKUP_PASSWORD)
        .migrate();
    assertThat(old.asOwner().sql("SELECT count(*) FROM service_state").query(Long.class).single())
        .isEqualTo(1);
    var importer =
        new RestoreImport(
            privacy.app.get(BackupCatalog.class),
            oldBackups,
            new RestoreTool(oldRunner),
            privacy.app.get(RestoreMarkerStore.class),
            privacy.app.get(LedgerFiles.class),
            privacy.app.get(ErasureLedger.class),
            clock,
            TestDatabase.BACKUP_PASSWORD,
            Duration.ofMinutes(5));

    var report = importer.run(name, RestoreGuards.Options.NONE, old.owner());

    assertThat(report.succeeded()).as(report.toString()).isTrue();
    assertThat(
            old.asOwner()
                .sql("SELECT max(version::int) FROM flyway_schema_history WHERE success")
                .query(Integer.class)
                .single())
        .isEqualTo(8);
    assertThat(old.asOwner().sql("SELECT count(*) FROM service_state").query(Long.class).single())
        .isEqualTo(1);
    assertThat(marker().stage()).isEqualTo(RestoreMarker.REDOING);
  }

  private static void deleteTree(java.nio.file.Path root) throws IOException {
    try (Stream<java.nio.file.Path> files = Files.walk(root)) {
      for (var path : files.sorted(Comparator.reverseOrder()).toList()) {
        Files.delete(path);
      }
    }
  }
}
