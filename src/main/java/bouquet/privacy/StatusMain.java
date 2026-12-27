package bouquet.privacy;

import bouquet.ordering.calculation.RetentionCutoff;
import bouquet.privacy.calculation.ErasureProgress;
import bouquet.privacy.calculation.LedgerLines;
import bouquet.privacy.calculation.StatusRules;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Properties;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * status の警告を調べる軽い主クラス（Spring の文脈を起こさない。NFR10.39、NFR10.40）。
 *
 * <p>保存場所への問い合わせは、つなぎの待ち 2 秒、文の待ち 2 秒まで。保存場所が使えないときも、ファイルから読めた分の警告と理由を示す。 警告があれば終了番号 1、なければ
 * 0。出力に、氏名、パスワード、ファイルの名前を出さない。
 */
public final class StatusMain {
  private static final ZoneId JAPAN = ZoneId.of("Asia/Tokyo");
  private static final Duration BACKUP_KEEP = Duration.ofDays(31);

  private StatusMain() {}

  /** 環境の値 DB_URL、DB_APP_PASSWORD と、引数 {@code --ledger <場所> --backups <場所>} を使う。 */
  public static void main(String[] arguments) {
    var ledger = Path.of("ledger");
    var backups = Path.of("backups");
    for (var index = 0; index + 1 < arguments.length; index += 2) {
      switch (arguments[index]) {
        case "--ledger" -> ledger = Path.of(arguments[index + 1]);
        case "--backups" -> backups = Path.of(arguments[index + 1]);
        default -> {
          System.err.println("使い方: StatusMain [--ledger <場所>] [--backups <場所>]");
          System.exit(2);
        }
      }
    }
    System.exit(
        run(
            ledger,
            backups,
            System.getenv("DB_URL"),
            System.getenv("DB_APP_PASSWORD"),
            System.out));
  }

  /** 警告を out に示す。警告があれば 1、なければ 0。 */
  public static int run(
      Path ledger, Path backups, @Nullable String url, @Nullable String password, PrintStream out) {
    var now = Instant.now(java.time.Clock.systemUTC());
    var files = new LedgerFiles(new DiskLedgerIo(), ledger.toString());
    var requests = new ErasureLedger(files);
    var stalledAt = (Instant) null;
    var corrupt = 0;
    try {
      for (var request : requests.scan()) {
        var reading = request.reading();
        if (reading.kind() == LedgerLines.Kind.CORRUPT) {
          corrupt++;
        } else if (reading.progress() == ErasureProgress.CHECKING
            || reading.progress() == ErasureProgress.EXECUTING) {
          var written = now.minus(requests.sinceLastWrite(request.requestId(), now));
          if (stalledAt == null || written.isBefore(stalledAt)) {
            stalledAt = written;
          }
        }
      }
    } catch (LedgerWriteException e) {
      corrupt++;
    }
    var daily = new DailyRunStore(files).read();
    var input =
        new StatusRules.Input(
            now,
            newestBackup(backups),
            Files.isWritable(ledger) && Files.isWritable(ledger.resolve("erasure")),
            stalledAt,
            false,
            expiredBackupRemains(backups, now),
            usableSpace(ledger),
            modeOf(backups),
            modeOf(ledger),
            daily.map(DailyRunStore.DailyRunRecord::startedAt).orElse(null),
            false,
            corrupt,
            false);
    var database = ask(url, password, now);
    input =
        input
            .withExpiredOrdersRemain(database.expiredOrdersRemain())
            .withSuspendedWithoutMarker(
                database.suspended() && !Files.exists(ledger.resolve("restore-marker.json")));
    var warnings = StatusRules.warningsOf(input);
    for (var warning : warnings) {
      out.println("警告: " + warning.text());
    }
    if (database.unreachable()) {
      out.println("警告: 保存場所に問い合わせられませんでした。期限切れの受注と休止の確かめは省きました。");
    }
    if (warnings.isEmpty() && !database.unreachable()) {
      out.println("控えと求めの記録に、警告はありません。");
      return 0;
    }
    return 1;
  }

  /** 保存場所への問い合わせの結果。 */
  private record Database(boolean expiredOrdersRemain, boolean suspended, boolean unreachable) {}

  private static Database ask(@Nullable String url, @Nullable String password, Instant now) {
    if (url == null || url.isBlank() || password == null) {
      return new Database(false, false, true);
    }
    var properties = new Properties();
    properties.setProperty("user", "bouquet_app");
    properties.setProperty("password", password);
    properties.setProperty("connectTimeout", "2");
    properties.setProperty("socketTimeout", "2");
    var cutoff = RetentionCutoff.latestExpiredCountDate(LocalDate.ofInstant(now, JAPAN));
    try (var connection = DriverManager.getConnection(url, properties);
        var statement =
            connection.prepareStatement(
                "SELECT EXISTS (SELECT 1 FROM shop_order WHERE anonymized_at IS NULL"
                    + " AND ((status = 'shipped' AND shipped_on <= ?)"
                    + " OR (status <> 'shipped' AND delivery_date <= ?))),"
                    + " (SELECT is_suspended FROM service_state WHERE service_state_id = 'service')")) {
      statement.setQueryTimeout(2);
      statement.setObject(1, cutoff);
      statement.setObject(2, cutoff);
      try (var result = statement.executeQuery()) {
        result.next();
        return new Database(result.getBoolean(1), result.getBoolean(2), false);
      }
    } catch (SQLException e) {
      return new Database(false, false, true);
    }
  }

  private static @Nullable Instant newestBackup(Path backups) {
    try (Stream<Path> children = Files.list(backups)) {
      return children
          .filter(path -> path.getFileName().toString().endsWith(".dump"))
          .map(StatusMain::modified)
          .filter(java.util.Objects::nonNull)
          .max(Instant::compareTo)
          .orElse(null);
    } catch (IOException e) {
      return null;
    }
  }

  private static boolean expiredBackupRemains(Path backups, Instant now) {
    try (Stream<Path> children = Files.list(backups)) {
      return children
          .filter(path -> path.getFileName().toString().endsWith(".dump"))
          .map(StatusMain::modified)
          .filter(java.util.Objects::nonNull)
          .anyMatch(time -> Duration.between(time, now).compareTo(BACKUP_KEEP) > 0);
    } catch (IOException e) {
      return false;
    }
  }

  private static @Nullable Instant modified(Path path) {
    try {
      return Files.getLastModifiedTime(path).toInstant();
    } catch (IOException e) {
      return null;
    }
  }

  private static long usableSpace(Path ledger) {
    try {
      return Files.getFileStore(Files.exists(ledger) ? ledger : Path.of(".")).getUsableSpace();
    } catch (IOException e) {
      return 0;
    }
  }

  private static int modeOf(Path path) {
    try {
      var mode = 0;
      for (var permission : Files.getPosixFilePermissions(path)) {
        mode |=
            switch (permission) {
              case OWNER_READ -> 0400;
              case OWNER_WRITE -> 0200;
              case OWNER_EXECUTE -> 0100;
              case GROUP_READ -> 0040;
              case GROUP_WRITE -> 0020;
              case GROUP_EXECUTE -> 0010;
              case OTHERS_READ -> 0004;
              case OTHERS_WRITE -> 0002;
              case OTHERS_EXECUTE -> 0001;
            };
      }
      return mode;
    } catch (IOException | UnsupportedOperationException e) {
      return -1;
    }
  }
}
