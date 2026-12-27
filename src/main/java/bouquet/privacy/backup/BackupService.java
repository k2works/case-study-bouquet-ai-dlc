package bouquet.privacy.backup;

import bouquet.privacy.calculation.BackupNames;
import bouquet.shared.database.DatabaseSettings;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.FileAttribute;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Properties;
import java.util.Set;
import java.util.function.LongSupplier;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.info.BuildProperties;
import org.springframework.stereotype.Component;

/**
 * 控えを作る（BR49.1。reliability-design.md の 7.1）。
 *
 * <p>時点の印を保ったまま件数と本数と表の名前を数え、その印で書き出し、目次を確かめ、一覧を先に、控えを最後に確定する。作れなくても業務は止めない。
 * ロックを持っている証拠を受け取らなければ作らない。
 */
@Component
public class BackupService {
  private static final Logger LOG = LoggerFactory.getLogger(BackupService.class);
  private static final ZoneId JAPAN = ZoneId.of("Asia/Tokyo");
  private static final Duration DEFAULT_TIMEOUT = Duration.ofMinutes(10);
  private static final Duration LEFTOVER_AGE = Duration.ofHours(1);
  private static final long MIN_FREE_BYTES = 1L << 30;
  private static final Pattern TABLE_DATA = Pattern.compile("TABLE DATA public (\\S+)");
  private static final FileAttribute<?> PRIVATE_FILE =
      PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------"));

  private final BackupProcess process;
  private final Clock clock;
  private final Path directory;
  private final String appVersion;
  private final Duration timeout;
  private final LongSupplier freeSpace;

  @Autowired
  BackupService(
      ToolRunner runner,
      Clock clock,
      @Value("${bouquet.backup.directory:backups}") Path directory,
      ObjectProvider<BuildProperties> build) {
    this(
        runner,
        clock,
        directory,
        build.getIfAvailable() == null ? "unknown" : build.getObject().getVersion(),
        DEFAULT_TIMEOUT,
        null);
  }

  /** 試験と手元の命令のために、上限と空きの測り方を渡せる形。 */
  public BackupService(
      ToolRunner runner,
      Clock clock,
      Path directory,
      String appVersion,
      Duration timeout,
      LongSupplier freeSpace) {
    this.process = new BackupProcess(runner);
    this.clock = clock;
    this.directory = directory;
    this.appVersion = appVersion;
    this.timeout = timeout;
    this.freeSpace = freeSpace == null ? this::usableSpace : freeSpace;
  }

  /** 控えを置く場所。 */
  public Path directory() {
    return directory;
  }

  /**
   * 控えを作る。
   *
   * @param kind 種類。daily と manual は bouquet_backup、upgrade と before-restore は持ち主で取る
   * @param credentials 使い手のつなぎ方
   * @param lock 勧告ロックを持っている証拠
   * @param force 同じ日に daily があっても作る
   */
  public BackupResult create(
      BackupKind kind, DatabaseSettings credentials, LockProof lock, boolean force) {
    var started = System.nanoTime();
    if (!lock.isHeld()) {
      return failed("no-lock");
    }
    try {
      Files.createDirectories(
          directory,
          PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")));
      removeLeftovers();
      var now = clock.instant();
      var today = now.atZone(JAPAN).toLocalDate();
      if (kind == BackupKind.DAILY && !force && hasDailyOn(today.toString())) {
        LOG.atInfo().addKeyValue("event", "backup.skipped").log("同じ日の控えがあるため作りませんでした。");
        return new BackupResult.Skipped("already-today");
      }
      if (freeSpace.getAsLong() < requiredSpace()) {
        return failed("no-space");
      }
      var name = nameFor(now);
      var partial = directory.resolve(BackupNames.partialNameOf(name));
      var endpoint = Endpoint.of(credentials);
      return write(kind, endpoint, name, partial, started);
    } catch (IOException e) {
      LOG.atError().addKeyValue("event", "backup.failed").setCause(e).log("控えを作れませんでした。");
      return failed("dump-failed");
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return failed("dump-failed");
    }
  }

  // 時点の印は、書き出しが終わったらすぐ閉じる（長く開けない）。閉じる処理は繰り返しても安全。
  @SuppressWarnings("try")
  private BackupResult write(
      BackupKind kind, Endpoint endpoint, String name, Path partial, long started)
      throws IOException, InterruptedException {
    var dumpFile = directory.resolve(name);
    var manifestFile = directory.resolve(BackupNames.manifestNameOf(name));
    var manifestTemp = directory.resolve(BackupNames.manifestNameOf(name) + ".tmp");
    var listing = directory.resolve(name + ".list.tmp");
    Files.createFile(partial, PRIVATE_FILE);
    var manifestTempMade = false;
    var finished = false;
    try (var snapshot = Snapshot.open(endpoint)) {
      var facts = snapshot.facts();
      var dumped = process.dump(endpoint, snapshot.id(), partial, timeout);
      if (dumped.timedOut()) {
        return failed("timeout");
      }
      if (!dumped.succeeded()) {
        return failed("dump-failed", dumped.stderr());
      }
      snapshot.close();
      Files.createFile(listing, PRIVATE_FILE);
      var listed = process.list(partial, listing, timeout);
      if (listed.timedOut()) {
        return failed("timeout");
      }
      if (!listed.succeeded() || !hasEveryTable(listing, facts.tables())) {
        return failed("unreadable", listed.stderr());
      }
      var now = clock.instant();
      var manifest =
          new BackupManifest(
              name,
              kind.wire(),
              now.toString(),
              now.atZone(JAPAN).toLocalDate().toString(),
              appVersion,
              facts.schemaVersion(),
              facts.orders(),
              facts.stockLots(),
              facts.stockRemaining(),
              facts.purchaseOrders(),
              facts.purchaseQuantity(),
              "sha256:" + sha256(partial),
              Files.size(partial));
      try {
        Files.createFile(manifestTemp, PRIVATE_FILE);
        manifestTempMade = true;
        Files.writeString(manifestTemp, manifest.toJson(), StandardCharsets.UTF_8);
        force(manifestTemp);
        move(manifestTemp, manifestFile);
        manifestTempMade = false;
        move(partial, dumpFile);
        forceDirectory();
      } catch (IOException e) {
        Files.deleteIfExists(manifestFile);
        return failed("manifest-failed");
      }
      finished = true;
      LOG.atInfo()
          .addKeyValue("event", "backup.completed")
          .addKeyValue("kind", kind.wire())
          .addKeyValue("millis", Duration.ofNanos(System.nanoTime() - started).toMillis())
          .addKeyValue("sizeBytes", manifest.sizeBytes())
          .log("控えを作りました。");
      return new BackupResult.Created(manifest);
    } catch (SQLException e) {
      return failed("db-unreachable");
    } finally {
      Files.deleteIfExists(listing);
      if (!finished) {
        Files.deleteIfExists(partial);
        if (manifestTempMade) {
          Files.deleteIfExists(manifestTemp);
        }
      }
    }
  }

  private static BackupResult.Failed failed(String reason) {
    return failed(reason, "");
  }

  private static BackupResult.Failed failed(String reason, String errorText) {
    LOG.atError()
        .addKeyValue("event", "backup.failed")
        .addKeyValue("reason", reason)
        .addKeyValue("cause", causeOf(errorText))
        .log("控えを作れませんでした。");
    return new BackupResult.Failed(reason);
  }

  /** 標準エラーを種類に分ける。本文は残さない（個人情報が混ざり得るため）。 */
  static String causeOf(String errorText) {
    var text = errorText.toLowerCase(java.util.Locale.ROOT);
    if (text.contains("no space")) {
      return "no-space";
    }
    if (text.contains("permission denied")) {
      return "permission";
    }
    if (text.contains("connection") || text.contains("could not connect")) {
      return "connection";
    }
    if (text.isBlank()) {
      return "none";
    }
    return "other";
  }

  private long requiredSpace() throws IOException {
    long latest = 0;
    try (Stream<Path> files = Files.list(directory)) {
      for (var file : files.filter(f -> BackupNames.isValid(f.getFileName().toString())).toList()) {
        latest = Math.max(latest, Files.size(file));
      }
    }
    return Math.max(MIN_FREE_BYTES, latest * 2);
  }

  private long usableSpace() {
    try {
      return Files.getFileStore(directory).getUsableSpace();
    } catch (IOException e) {
      return 0;
    }
  }

  private String nameFor(java.time.Instant now) {
    for (var sequence = 0; sequence <= BackupNames.MAX_SEQUENCE; sequence++) {
      var name = BackupNames.nameFor(now, sequence);
      if (!Files.exists(directory.resolve(name))
          && !Files.exists(directory.resolve(BackupNames.partialNameOf(name)))
          && !Files.exists(directory.resolve(BackupNames.manifestNameOf(name)))) {
        return name;
      }
    }
    throw new IllegalStateException("同じ秒の控えが多すぎます。");
  }

  private boolean hasDailyOn(String day) throws IOException {
    try (Stream<Path> files = Files.list(directory)) {
      for (var file : files.toList()) {
        var fileName = file.getFileName().toString();
        if (!fileName.endsWith(".dump.json")) {
          continue;
        }
        var manifest = BackupManifest.parse(Files.readString(file, StandardCharsets.UTF_8));
        if (manifest.isPresent()
            && manifest.get().kind().equals("daily")
            && manifest.get().createdOn().equals(day)
            && Files.exists(directory.resolve(manifest.get().name()))) {
          return true;
        }
      }
    }
    return false;
  }

  /** 1 時間以上前の書きかけと、控えのない一覧を消す。 */
  private void removeLeftovers() throws IOException {
    var limit = clock.instant().minus(LEFTOVER_AGE);
    try (Stream<Path> files = Files.list(directory)) {
      for (var file : files.toList()) {
        var fileName = file.getFileName().toString();
        if (BackupNames.isPartial(fileName)) {
          if (Files.isRegularFile(file)
              && Files.getLastModifiedTime(file).toInstant().isBefore(limit)) {
            Files.deleteIfExists(file);
          }
        } else if (fileName.endsWith(".dump.json")
            && !Files.exists(
                directory.resolve(fileName.substring(0, fileName.length() - ".json".length())))) {
          Files.deleteIfExists(file);
        }
      }
    }
  }

  private static boolean hasEveryTable(Path listing, Set<String> tables) throws IOException {
    var found = new HashSet<String>();
    try (var lines = Files.lines(listing, StandardCharsets.UTF_8)) {
      lines.forEach(line -> {
        var matcher = TABLE_DATA.matcher(line);
        if (matcher.find()) {
          found.add(matcher.group(1));
        }
      });
    }
    return found.containsAll(tables);
  }

  private static String sha256(Path file) throws IOException {
    try (var input = Files.newInputStream(file)) {
      var digest = MessageDigest.getInstance("SHA-256");
      var buffer = new byte[1 << 16];
      int read;
      while ((read = input.read(buffer)) >= 0) {
        digest.update(buffer, 0, read);
      }
      return HexFormat.of().formatHex(digest.digest());
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  private static void force(Path file) throws IOException {
    try (var channel = FileChannel.open(file, StandardOpenOption.WRITE)) {
      channel.force(true);
    }
  }

  private void forceDirectory() {
    try (var channel = FileChannel.open(directory, StandardOpenOption.READ)) {
      channel.force(true);
    } catch (IOException e) {
      // 親ディレクトリの書き出しを確かめられない環境（一部の共有ディレクトリ）。名前の替えは済んでいる。
    }
  }

  private static void move(Path from, Path to) throws IOException {
    try {
      Files.move(from, to, StandardCopyOption.ATOMIC_MOVE);
    } catch (AtomicMoveNotSupportedException e) {
      Files.move(from, to, StandardCopyOption.REPLACE_EXISTING);
    }
  }

  /** 時点の印を持つ、読み取り専用の取引。閉じるまで印は有効。 */
  private record Facts(
      int schemaVersion,
      long orders,
      long stockLots,
      long stockRemaining,
      long purchaseOrders,
      long purchaseQuantity,
      Set<String> tables) {}

  private static final class Snapshot implements AutoCloseable {
    private final Connection connection;
    private final String id;
    private boolean open = true;

    private Snapshot(Connection connection, String id) {
      this.connection = connection;
      this.id = id;
    }

    static Snapshot open(Endpoint endpoint) throws SQLException {
      var properties = new Properties();
      properties.setProperty("user", endpoint.user());
      properties.setProperty("password", endpoint.password());
      properties.setProperty("connectTimeout", "5");
      properties.setProperty("ApplicationName", "bouquet-backup");
      properties.setProperty("logServerErrorDetail", "false");
      var connection = DriverManager.getConnection(endpoint.jdbcUrl(), properties);
      try {
        connection.setReadOnly(true);
        connection.setAutoCommit(false);
        connection.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
        try (var statement = connection.createStatement();
            var result = statement.executeQuery("SELECT pg_export_snapshot()")) {
          result.next();
          return new Snapshot(connection, result.getString(1));
        }
      } catch (SQLException | RuntimeException e) {
        connection.close();
        throw e;
      }
    }

    String id() {
      return id;
    }

    Facts facts() throws SQLException {
      try (var statement = connection.createStatement()) {
        int version;
        try (var result =
            statement.executeQuery(
                "SELECT version FROM flyway_schema_history WHERE success"
                    + " ORDER BY installed_rank DESC LIMIT 1")) {
          result.next();
          version = Integer.parseInt(result.getString(1));
        }
        // 古い版の保存場所には、後の版の表がない。表を調べてから、あるものだけ数える（なければ 0）。
        var tables = new HashSet<String>();
        try (var result =
            statement.executeQuery(
                "SELECT table_name FROM information_schema.tables"
                    + " WHERE table_schema = 'public' AND table_type = 'BASE TABLE'")) {
          while (result.next()) {
            tables.add(result.getString(1));
          }
        }
        long orders =
            tables.contains("shop_order") ? one(statement, "SELECT count(*) FROM shop_order") : 0;
        long lots = 0;
        long remaining = 0;
        if (tables.contains("stock_lot")) {
          try (var result =
              statement.executeQuery(
                  "SELECT count(*), COALESCE(sum(remaining_quantity), 0) FROM stock_lot")) {
            result.next();
            lots = result.getLong(1);
            remaining = result.getLong(2);
          }
        }
        long purchases = 0;
        long quantity = 0;
        if (tables.contains("purchase_order")) {
          try (var result =
              statement.executeQuery(
                  "SELECT count(*), COALESCE(sum(ordered_quantity), 0) FROM purchase_order")) {
            result.next();
            purchases = result.getLong(1);
            quantity = result.getLong(2);
          }
        }
        return new Facts(version, orders, lots, remaining, purchases, quantity, tables);
      }
    }

    private static long one(java.sql.Statement statement, String sql) throws SQLException {
      try (var result = statement.executeQuery(sql)) {
        result.next();
        return result.getLong(1);
      }
    }

    @Override
    public void close() throws SQLException {
      if (open) {
        open = false;
        connection.rollback();
        connection.close();
      }
    }
  }
}
