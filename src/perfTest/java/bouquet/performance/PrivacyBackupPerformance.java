package bouquet.performance;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.accounts.Accounts;
import bouquet.privacy.StatusMain;
import bouquet.privacy.backup.BackupCatalog;
import bouquet.privacy.backup.BackupKind;
import bouquet.privacy.backup.BackupResult;
import bouquet.privacy.backup.BackupService;
import bouquet.shared.ServiceFlag;
import bouquet.shared.database.DatabaseSettings;
import bouquet.testing.ContainerToolRunner;
import bouquet.testing.Staff;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.jdbc.core.simple.JdbcClient;

/** 控えと古い控えの消去、休止の判定、status、ログインの状態を終える速さ（Step 38）。結果は build/reports/performance/u8-backup.md。 */
@Tag("u8")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@DisplayName("控えと状態の確かめの速さ（NFR1.53 から NFR1.56、NFR1.59、NFR2.30、NFR2.31）")
class PrivacyBackupPerformance {
  private static final LocalDate TODAY = LocalDate.of(2026, 4, 1);
  private static final Measurements MEASUREMENTS = new Measurements();

  private static TestDatabase database;
  private static TestApp app;
  private static JdbcClient owner;
  private static Path ledger;
  private static Path backups;

  @BeforeAll
  static void start() throws IOException {
    ledger = Files.createTempDirectory(Path.of("build"), "perf-u8b-ledger");
    backups = Files.createTempDirectory(Path.of("build"), "perf-u8b-backups");
    database = TestDatabase.durable();
    app =
        TestApp.withoutWeb(
            database.app(),
            new TestClock("2026-04-01T00:15:00Z"),
            "bouquet.ledger.directory=" + ledger,
            "bouquet.backup.directory=" + backups);
    Staff.createSatoWithPassword(app);
    owner = database.asOwner();
    ScaleData.insert(owner, TODAY);
    PrivacyScaleData.insert(owner, TODAY);
    MEASUREMENTS.note(
        "負荷平均（測る前）: " + ManagementFactory.getOperatingSystemMXBean().getSystemLoadAverage());
  }

  @AfterAll
  static void stop() throws IOException {
    MEASUREMENTS.write(
        Path.of("build/reports/performance/u8-backup.md"),
        "U8 の控えと状態の確かめの速さ",
        PrivacyScaleData.ADDED);
    app.close();
    database.container().stop();
  }

  private static DatabaseSettings backupUser() {
    var base = database.app();
    return new DatabaseSettings(base.url(), DatabaseSettings.BACKUP, TestDatabase.BACKUP_PASSWORD);
  }

  @Test
  @Order(1)
  @DisplayName("1 年分の控えの作成は 5 回とも 5 分以内（上限 10 分）、大きさは 150 MB 以内（NFR1.53、NFR2.30）")
  void backupIsFastAndSmall() throws IOException {
    var runner = new ContainerToolRunner(database.container().getContainerId());
    var service =
        new BackupService(
            runner,
            Clock.systemUTC(),
            backups,
            "perf",
            Duration.ofMinutes(10),
            () -> Long.MAX_VALUE);
    for (var round = 1; round <= 5; round++) {
      var started = System.nanoTime();
      var result = service.create(BackupKind.MANUAL, backupUser(), () -> true, true);
      var taken = Duration.ofNanos(System.nanoTime() - started);
      assertThat(result).isInstanceOf(BackupResult.Created.class);
      var manifest = ((BackupResult.Created) result).manifest();
      MEASUREMENTS.note(
          "控えの作成 %d 回目: %d ミリ秒、%d バイト".formatted(round, taken.toMillis(), manifest.sizeBytes()));
      assertThat(taken).isLessThanOrEqualTo(Duration.ofMinutes(5));
      assertThat(manifest.sizeBytes()).isLessThanOrEqualTo(150L * 1024 * 1024);
    }
  }

  @Test
  @Order(2)
  @DisplayName("古い控え 40 個と求めの記録 1,000 ファイルで、一覧の読み取りは 0.5 秒以内、status は 3 秒以内（NFR1.54、NFR1.59）")
  void catalogAndStatusAreFast() throws IOException {
    String real;
    try (var names = Files.list(backups)) {
      real =
          names
              .map(path -> path.getFileName().toString())
              .filter(name -> name.endsWith(".dump"))
              .sorted()
              .findFirst()
              .orElseThrow();
    }
    PrivacyScaleData.multiplyBackups(backups, real.substring(0, real.length() - ".dump".length()));
    PrivacyScaleData.writeLedger(ledger, PrivacyScaleData.LEDGER_MEASURED);
    var catalog = app.get(BackupCatalog.class);
    for (var round = 0; round < 20; round++) {
      MEASUREMENTS.measure("控えの一覧の読み取り（45 個前後）", () -> catalog.list());
    }
    for (var round = 0; round < 5; round++) {
      MEASUREMENTS.measure(
          "status の警告の確かめ（使えるとき）",
          () ->
              StatusMain.run(
                  ledger,
                  backups,
                  database.app().url(),
                  database.app().password(),
                  new PrintStream(new ByteArrayOutputStream())));
    }
    MEASUREMENTS.assertWithin("控えの一覧の読み取り", 20, Duration.ofMillis(500));
    MEASUREMENTS.assertWithin("status の警告の確かめ", 5, Duration.ofSeconds(3));
  }

  @Test
  @Order(3)
  @DisplayName("休止の判定は 1 ミリ秒以内、ログインの状態 10,000 件を終えるのは 2 秒以内（NFR1.56、NFR1.59）")
  void flagAndSessionsAreFast() {
    var flag = new ServiceFlag();
    for (var round = 0; round < 1_000; round++) {
      MEASUREMENTS.measure("休止の判定 isSuspended", flag::isSuspended);
    }
    MEASUREMENTS.assertWithin("休止の判定", 1_000, Duration.ofMillis(1));
    owner
        .sql(
            """
            INSERT INTO customer_session (session_hash, customer_id, started_at, last_used_at)
            SELECT encode(sha256(n::text::bytea), 'hex'), :c, now(), now()
              FROM generate_series(1, 10000) n
            """)
        .param("c", PrivacyScaleData.BIG_CUSTOMER)
        .update();
    var started = System.nanoTime();
    var ended = app.get(Accounts.class).endAllSessions();
    var taken = Duration.ofNanos(System.nanoTime() - started);
    MEASUREMENTS.note("ログインの状態 %d 件を終える: %d ミリ秒".formatted(ended, taken.toMillis()));
    assertThat(ended).isGreaterThanOrEqualTo(10_000);
    assertThat(taken).isLessThanOrEqualTo(Duration.ofSeconds(2));
    assertThat(Instant.now(Clock.systemUTC())).isNotNull();
  }
}
