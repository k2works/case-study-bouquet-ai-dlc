package bouquet.privacy;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.privacy.backup.BackupKind;
import bouquet.privacy.backup.BackupResult;
import bouquet.privacy.backup.BackupService;
import bouquet.privacy.backup.LockProof;
import bouquet.privacy.calculation.RestoreGuards;
import bouquet.shared.database.DatabaseSettings;
import bouquet.testing.ContainerToolRunner;
import bouquet.testing.TestDatabase;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

/** 個人情報の文字列が、動作の記録、求めの記録、控えの一覧、外の命令の引数のどこにも出ないこと（NFR4.15、NFR10.35〜NFR10.38）。 */
@Tag("u8")
@DisplayName("個人情報を出さないことの走査（NFR4.15、NFR10.35〜NFR10.38）")
class PrivacyLogTest {
  private static final List<String> PERSONAL =
      List.of("届け先 花子", "東京都 1-1", "0312345678", "贈り主 太郎", "おめでとう", "得意先 ", "@example.com");

  private static PrivacyCase privacy;

  @BeforeAll
  static void start() {
    privacy = new PrivacyCase();
  }

  @AfterAll
  static void stop() {
    privacy.close();
  }

  private static String text(ILoggingEvent event) {
    var builder = new StringBuilder(event.getFormattedMessage());
    if (event.getKeyValuePairs() != null) {
      event
          .getKeyValuePairs()
          .forEach(pair -> builder.append(' ').append(pair.key).append('=').append(pair.value));
    }
    event
        .getMDCPropertyMap()
        .forEach((key, value) -> builder.append(' ').append(key).append('=').append(value));
    for (var error = event.getThrowableProxy(); error != null; error = error.getCause()) {
      builder.append(' ').append(error.getMessage());
    }
    return builder.toString();
  }

  @Test
  @DisplayName("消す、期限の消去、1 日 1 回の処理、控え、戻す、のすべてを動かして、個人情報の文字列が 1 件も見つからない")
  void noPersonalInformationAnywhere() throws Exception {
    privacy.clear();
    privacy.app.get(LedgerFiles.class).ensureDirectories();
    var appender = new ListAppender<ILoggingEvent>();
    appender.start();
    var root = (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
    var level = root.getLevel();
    // 製品の既定の水準（INFO）で集める。試験の準備の SQL（DEBUG）は製品の記録ではない。
    root.setLevel(Level.INFO);
    root.addAppender(appender);
    var runner = new ContainerToolRunner(privacy.database.container().getContainerId());
    try {
      var shipped = privacy.customer();
      var open = privacy.customer();
      var expired = privacy.customer();
      privacy.order("O000001", shipped, "shipped", LocalDate.of(2026, 12, 20));
      privacy.order("O000002", open, "accepted", LocalDate.of(2027, 1, 20));
      privacy.order("O000003", expired, "shipped", LocalDate.of(2024, 1, 10));
      privacy.entry("e1", "O000001", shipped);
      var protection = privacy.app.get(PrivacyProtection.class);
      protection.requestErasure(PrivacyCase.STAFF, shipped, 1);
      protection.requestErasure(PrivacyCase.STAFF, open, 1);
      protection.runRetention();
      protection.runDaily();

      var clock = Clock.fixed(Instant.parse(PrivacyCase.NOW), ZoneOffset.UTC);
      var backups =
          new BackupService(
              runner,
              clock,
              privacy.backupDirectory(),
              "test-1.0",
              Duration.ofMinutes(10),
              () -> Long.MAX_VALUE);
      LockProof held = () -> true;
      var base = privacy.database.app();
      var created =
          backups.create(
              BackupKind.MANUAL,
              new DatabaseSettings(
                  base.url(), DatabaseSettings.BACKUP, TestDatabase.BACKUP_PASSWORD),
              held,
              true);
      var name = ((BackupResult.Created) created).manifest().name();
      var importer =
          new RestoreImport(
              privacy.app.get(bouquet.privacy.backup.BackupCatalog.class),
              backups,
              new bouquet.privacy.backup.RestoreTool(runner),
              privacy.app.get(RestoreMarkerStore.class),
              privacy.app.get(LedgerFiles.class),
              privacy.app.get(ErasureLedger.class),
              clock,
              TestDatabase.BACKUP_PASSWORD,
              Duration.ofMinutes(5));
      var imported = importer.run(name, RestoreGuards.Options.NONE, privacy.database.owner());
      assertThat(imported.succeeded()).isTrue();
      protection.redoAfterRestore();
    } finally {
      root.detachAppender(appender);
      root.setLevel(level);
    }

    var logged = appender.list.stream().map(PrivacyLogTest::text).toList();
    assertThat(logged).as("動作の記録が出ている").isNotEmpty();
    assertThat(logged).anyMatch(line -> line.contains("privacy.erasure-completed"));
    assertThat(logged).anyMatch(line -> line.contains("daily.run-completed"));
    assertThat(logged).anyMatch(line -> line.contains("backup.completed"));
    assertThat(logged).anyMatch(line -> line.contains("restore.step-completed"));
    var surfaces = new ArrayList<String>(logged);
    surfaces.addAll(filesUnder(privacy.ledgerDirectory, false));
    surfaces.addAll(filesUnder(privacy.backupDirectory(), true));
    for (var call : runner.calls()) {
      surfaces.add(String.join(" ", call.command()));
    }
    for (var surface : surfaces) {
      for (var personal : PERSONAL) {
        assertThat(surface).as("個人情報の文字列 %s".formatted(personal)).doesNotContain(personal);
      }
      assertThat(surface).doesNotContain(TestDatabase.BACKUP_PASSWORD);
    }
    for (var call : runner.calls()) {
      assertThat(String.join(" ", call.command()))
          .doesNotContain(privacy.database.owner().password());
    }
  }

  /** 置き場所の中の、ファイルの名前と中身。控えの本体（.dump）は、個人情報を含むのが前提なので、名前だけ。 */
  private static List<String> filesUnder(Path root, boolean namesOnlyForDumps) throws IOException {
    var found = new ArrayList<String>();
    try (Stream<Path> files = Files.walk(root)) {
      for (var file : files.filter(Files::isRegularFile).toList()) {
        found.add(file.getFileName().toString());
        if (namesOnlyForDumps && file.getFileName().toString().endsWith(".dump")) {
          continue;
        }
        found.add(Files.readString(file, StandardCharsets.UTF_8));
      }
    }
    return found;
  }
}
