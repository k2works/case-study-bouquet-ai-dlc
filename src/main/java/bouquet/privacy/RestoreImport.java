package bouquet.privacy;

import bouquet.privacy.backup.AdvisoryLock;
import bouquet.privacy.backup.BackupCatalog;
import bouquet.privacy.backup.BackupEntry;
import bouquet.privacy.backup.BackupKind;
import bouquet.privacy.backup.BackupResult;
import bouquet.privacy.backup.BackupService;
import bouquet.privacy.backup.RestoreTool;
import bouquet.privacy.calculation.RestoreGuards;
import bouquet.shared.database.DatabaseMigration;
import bouquet.shared.database.DatabaseSettings;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.stereotype.Component;

/**
 * 控えから戻す手順の前半（reliability-design.md の 8.2 の (1) から
 * (8)）。確かめる、印を作る、戻す前の写しを取る、取り込む、表の変更を行う、取り込み直後の件数を確かめる、印を redoing にする。
 *
 * <p>取り込みが終わるまで、印は restoring のまま。同じ命令をもう一度行うと、戻す前の写しを取り直さず、取り込みからやり直す（BR49.6）。 持ち主の使い手でだけ動かす。
 */
@Component
class RestoreImport {
  private static final Logger LOG = LoggerFactory.getLogger(RestoreImport.class);
  private static final ZoneId JAPAN = ZoneId.of("Asia/Tokyo");
  private static final int JOBS = 2;
  private static final long MIN_FREE_BYTES = 1024L * 1024 * 1024;

  private final BackupCatalog catalog;
  private final BackupService backups;
  private final RestoreTool tool;
  private final RestoreMarkerStore markers;
  private final LedgerFiles files;
  private final ErasureLedger ledger;
  private final Clock clock;
  private final String backupPassword;
  private final Duration timeout;

  @org.springframework.beans.factory.annotation.Autowired
  RestoreImport(
      BackupCatalog catalog,
      BackupService backups,
      RestoreTool tool,
      RestoreMarkerStore markers,
      LedgerFiles files,
      ErasureLedger ledger,
      Clock clock,
      @Value("${bouquet.database.backup-password:}") String backupPassword) {
    this(
        catalog,
        backups,
        tool,
        markers,
        files,
        ledger,
        clock,
        backupPassword,
        Duration.ofMinutes(30));
  }

  RestoreImport(
      BackupCatalog catalog,
      BackupService backups,
      RestoreTool tool,
      RestoreMarkerStore markers,
      LedgerFiles files,
      ErasureLedger ledger,
      Clock clock,
      String backupPassword,
      Duration timeout) {
    this.catalog = catalog;
    this.backups = backups;
    this.tool = tool;
    this.markers = markers;
    this.files = files;
    this.ledger = ledger;
    this.clock = clock;
    this.backupPassword = backupPassword;
    this.timeout = timeout;
  }

  RestoreImportReport run(
      String backupName, RestoreGuards.Options options, DatabaseSettings owner) {
    var reading = markers.read();
    if (reading.unreadable()) {
      return refused(backupName, List.of("戻す途中の印を読めません。印を確かめてから、もう一度行ってください。"), List.of());
    }
    var existing = reading.marker();
    if (existing.isPresent() && RestoreMarker.REDOING.equals(existing.get().stage())) {
      return new RestoreImportReport(
          true,
          List.of(),
          "",
          List.of("取り込みは終わっています。./bouquet restore --continue で、消し直しと確かめを続けてください。"),
          existing.get().backupName(),
          existing.get().safetyCopyName());
    }
    var migration = new DatabaseMigration(dataSource(owner), backupPassword);
    var entry = catalog.find(backupName);
    var today = LocalDate.ofInstant(clock.instant(), JAPAN);
    var verdict = RestoreGuards.check(situation(entry, migration, today), options);
    if (!verdict.mayProceed()) {
      return refused(
          backupName, verdict.refusals().stream().map(r -> r.text()).toList(), verdict.warnings());
    }
    var warnings = new ArrayList<>(verdict.warnings());
    var name = entry.orElseThrow().name();

    // (5) 印。続きのときは、作り直さず、戻す前の写しの名前を残して、控えの名前だけ替える。
    RestoreMarker marker;
    if (existing.isPresent()) {
      var previous = existing.get();
      marker =
          new RestoreMarker(
              RestoreMarker.RESTORING,
              previous.restoreId(),
              previous.orderNumberFloor(),
              previous.safetyCopyName(),
              name,
              acceptedOf(options),
              previous.ledgerMissingAccepted() || options.withoutErasureRecords(),
              previous.startedAt());
    } else {
      marker =
          new RestoreMarker(
              RestoreMarker.RESTORING,
              newRestoreId(),
              sequenceValue(owner),
              null,
              name,
              acceptedOf(options),
              options.withoutErasureRecords(),
              clock.instant());
    }
    markers.write(marker);

    // (6) 戻す前の写し。続きでは取り直さない。
    if (marker.safetyCopyName() == null && !options.skipSafetyCopy()) {
      var copy = takeSafetyCopy(owner);
      if (copy.isEmpty()) {
        markers.clear();
        return refused(name, List.of(RestoreGuards.Refusal.NO_SAFETY_COPY.text()), warnings);
      }
      marker =
          new RestoreMarker(
              marker.stage(),
              marker.restoreId(),
              marker.orderNumberFloor(),
              copy.get(),
              marker.backupName(),
              marker.accepted(),
              marker.ledgerMissingAccepted(),
              marker.startedAt());
      markers.write(marker);
    } else if (options.skipSafetyCopy() && marker.safetyCopyName() == null) {
      warnings.add("--skip-safety-copy を付けたため、戻す前の写しを取りません。");
    }

    // (7) 取り込み。
    var failure = importDump(owner, entry.get());
    if (!failure.isEmpty()) {
      return failed(marker, failure, warnings);
    }
    // (8) 表の変更。
    try {
      migration.migrate();
    } catch (RuntimeException e) {
      LOG.atError()
          .addKeyValue("event", "restore.step-failed")
          .addKeyValue("step", "migrate")
          .setCause(e)
          .log("戻した後の表の変更に失敗しました。印は restoring のままです。");
      return failed(marker, "migration-failed", warnings);
    }
    // (a) 取り込み直後の件数と本数が一覧と一致する。一覧のない控えは省く。
    var manifest = entry.get().manifest();
    if (manifest != null) {
      var counts = counts(owner);
      var same =
          counts.length == 5
              && counts[0] == manifest.orderCount()
              && counts[1] == manifest.stockLotCount()
              && counts[2] == manifest.stockRemainingTotal()
              && counts[3] == manifest.purchaseOrderCount()
              && counts[4] == manifest.purchaseQuantityTotal();
      if (!same) {
        return failed(marker, "counts", warnings);
      }
    }
    markers.write(marker.withStage(RestoreMarker.REDOING));
    LOG.atInfo()
        .addKeyValue("event", "restore.step-completed")
        .addKeyValue("step", "import")
        .log("控えの取り込みと表の変更が終わりました。");
    return new RestoreImportReport(
        true, List.of(), "", List.copyOf(warnings), name, marker.safetyCopyName());
  }

  private RestoreGuards.Situation situation(
      Optional<BackupEntry> entry, DatabaseMigration migration, LocalDate today) {
    var exists = entry.isPresent();
    var readable = exists && isReadable(entry.get());
    var root = files.root();
    var missing = !Files.isDirectory(root.resolve("erasure"));
    var ledgerReadable = true;
    var corrupt = 0;
    if (!missing) {
      try {
        corrupt =
            (int)
                ledger.scan().stream()
                    .filter(r ->
                        r.reading().kind() == bouquet.privacy.calculation.LedgerLines.Kind.CORRUPT)
                    .count();
      } catch (LedgerWriteException e) {
        ledgerReadable = false;
      }
    }
    var manifest = exists ? entry.get().manifest() : null;
    return new RestoreGuards.Situation(
        exists,
        readable,
        manifest == null ? -1 : manifest.schemaVersion(),
        migration.latestVersion(),
        ledgerReadable,
        missing,
        corrupt,
        exists ? entry.get().createdOn() : today,
        today,
        safetyCopyPossible(),
        manifest != null);
  }

  private boolean safetyCopyPossible() {
    try {
      var directory = catalog.directory();
      var existing = directory;
      while (existing != null && !Files.exists(existing)) {
        existing = existing.getParent();
      }
      return existing != null
          && Files.isWritable(existing)
          && Files.getFileStore(existing).getUsableSpace() >= MIN_FREE_BYTES;
    } catch (IOException | RuntimeException e) {
      return false;
    }
  }

  /** 控えが読めて、一覧がある控えは検査用の値が一覧と合う。 */
  private boolean isReadable(BackupEntry entry) {
    var file = catalog.directory().resolve(entry.name());
    if (!Files.isReadable(file)) {
      return false;
    }
    var manifest = entry.manifest();
    if (manifest == null) {
      return true;
    }
    try {
      return manifest.checksum().equals("sha256:" + sha256(file));
    } catch (IOException e) {
      return false;
    }
  }

  private Optional<String> takeSafetyCopy(DatabaseSettings owner) {
    try (var lock = AdvisoryLock.tryAcquire(owner).orElse(null)) {
      if (lock == null) {
        return Optional.empty();
      }
      var result = backups.create(BackupKind.BEFORE_RESTORE, owner, lock, true);
      if (result instanceof BackupResult.Created created) {
        return Optional.of(created.manifest().name());
      }
      return Optional.empty();
    }
  }

  /** 取り込む。ほかの接続を切ってから、pg_restore を行う。失敗の種類を返す。成功なら空。 */
  private String importDump(DatabaseSettings owner, BackupEntry entry) {
    try (var connection =
            DriverManager.getConnection(owner.url(), owner.username(), owner.password());
        var statement = connection.createStatement()) {
      statement.execute(
          "SELECT pg_terminate_backend(pid) FROM pg_stat_activity"
              + " WHERE datname = current_database() AND pid <> pg_backend_pid()");
    } catch (SQLException e) {
      return "db-unreachable";
    }
    try {
      var result = tool.restore(owner, catalog.directory().resolve(entry.name()), JOBS, timeout);
      if (result.timedOut()) {
        return "restore-timeout";
      }
      if (!result.succeeded()) {
        LOG.atError()
            .addKeyValue("event", "restore.step-failed")
            .addKeyValue("step", "import")
            .addKeyValue("exitCode", result.exitCode())
            .log("控えの取り込みに失敗しました。印は restoring のままです。");
        return "restore-failed";
      }
      return "";
    } catch (IOException e) {
      return "restore-failed";
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return "restore-failed";
    }
  }

  private long sequenceValue(DatabaseSettings owner) {
    try (var connection =
            DriverManager.getConnection(owner.url(), owner.username(), owner.password());
        var statement = connection.createStatement();
        var result =
            statement.executeQuery(
                "SELECT CASE WHEN is_called THEN last_value ELSE 0 END FROM order_number_seq")) {
      return result.next() ? result.getLong(1) : 0;
    } catch (SQLException e) {
      // 読めなければ空（0）。求めの記録が覚えている番号が、あとで連番を進める。
      return 0;
    }
  }

  private long[] counts(DatabaseSettings owner) {
    try (var connection =
            DriverManager.getConnection(owner.url(), owner.username(), owner.password());
        var statement = connection.createStatement();
        var result =
            statement.executeQuery(
                "SELECT (SELECT count(*) FROM shop_order), (SELECT count(*) FROM stock_lot),"
                    + " (SELECT COALESCE(sum(remaining_quantity), 0) FROM stock_lot),"
                    + " (SELECT count(*) FROM purchase_order),"
                    + " (SELECT COALESCE(sum(ordered_quantity), 0) FROM purchase_order)")) {
      result.next();
      return new long[] {
        result.getLong(1),
        result.getLong(2),
        result.getLong(3),
        result.getLong(4),
        result.getLong(5)
      };
    } catch (SQLException e) {
      return new long[0];
    }
  }

  private static DriverManagerDataSource dataSource(DatabaseSettings settings) {
    return new DriverManagerDataSource(settings.url(), settings.username(), settings.password());
  }

  private static String acceptedOf(RestoreGuards.Options options) {
    var accepted = new ArrayList<String>();
    if (options.allowOldBackup()) {
      accepted.add("allow-old-backup");
    }
    if (options.withoutErasureRecords()) {
      accepted.add("without-erasure-records");
    }
    if (options.skipSafetyCopy()) {
      accepted.add("skip-safety-copy");
    }
    return String.join(",", accepted);
  }

  private static String newRestoreId() {
    var bytes = new byte[16];
    ThreadLocalRandom.current().nextBytes(bytes);
    return HexFormat.of().formatHex(bytes);
  }

  private static RestoreImportReport refused(
      String name, List<String> refusals, List<String> warnings) {
    return new RestoreImportReport(
        false, List.copyOf(refusals), "", List.copyOf(warnings), name, null);
  }

  private static RestoreImportReport failed(
      RestoreMarker marker, String failure, List<String> warnings) {
    return new RestoreImportReport(
        false,
        List.of(),
        failure,
        List.copyOf(warnings),
        marker.backupName(),
        marker.safetyCopyName());
  }

  private static String sha256(Path file) throws IOException {
    try (InputStream input = Files.newInputStream(file)) {
      var digest = MessageDigest.getInstance("SHA-256");
      var buffer = new byte[1 << 16];
      int read;
      while ((read = input.read(buffer)) > 0) {
        digest.update(buffer, 0, read);
      }
      return HexFormat.of().formatHex(digest.digest());
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
