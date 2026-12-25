package com.example.bouquet.bootstrap;

import com.example.bouquet.shared.InputText;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.IntConsumer;
import java.util.stream.Collectors;

/**
 * 表の形の番号 5 のデータのファイルを、6 に移し替える（RD29）。
 *
 * <p>つなぎの使い回し（Hikari）を始める前に、1 本だけのつなぎで行う。列を足す命令は取り消せないので、移し替えの前にファイルの控えを作り、失敗したら控えで元に戻す。
 */
final class DatabaseMigration {

  /** 移し替えの前の、表の形の番号。 */
  static final int PREVIOUS_VERSION = 5;

  /** 列や表を足し、形の番号を書き換える命令。この順に 1 つずつ行う。 */
  private static final List<String> COMMANDS =
      List.of(
          "ALTER TABLE material ADD COLUMN " + DatabaseSchema.CHANGED_AT + " BEFORE version",
          "ALTER TABLE material ADD " + DatabaseSchema.MATERIAL_NAME_UNIQUE,
          "ALTER TABLE bouquet ADD COLUMN " + DatabaseSchema.CHANGED_AT + " BEFORE version",
          "ALTER TABLE bouquet ADD COLUMN " + DatabaseSchema.SUBMISSION_KEY + " BEFORE version",
          "ALTER TABLE bouquet ADD " + DatabaseSchema.SUBMISSION_KEY_UNIQUE,
          DatabaseSchema.PHOTO_TABLE,
          "UPDATE schema_version SET version = " + DatabaseSchema.VERSION);

  /** 列や表を足す段の数。 */
  static final int STEPS = COMMANDS.size();

  /** H2 のファイルを、ほかのプログラムが開いているときの番号。 */
  private static final int FILE_ALREADY_OPEN = 90020;

  private final Path location;
  private final Path file;
  private final Path backup;
  private final Path partial;
  private final IntConsumer beforeStep;

  /** データのファイルの場所（拡張子を除く）と、段を始める前に呼ぶもの（試験で失敗を起こすため）を受け取る。 */
  DatabaseMigration(Path location, IntConsumer beforeStep) {
    this.location = location;
    this.file = Path.of(location + ".mv.db");
    this.backup = Path.of(file + ".migrating");
    this.partial = Path.of(backup + ".part");
    this.beforeStep = beforeStep;
  }

  /** 要るときだけ移し替える。形の番号が 5 でも 6 でもないファイルなら、何も変えずに止まる。 */
  void run() {
    try {
      Files.deleteIfExists(partial);
      if (Files.exists(backup)) {
        recoverFromBackup();
      }
      if (!Files.exists(file)) {
        return;
      }
      Optional<Integer> version = readOnly(DatabaseMigration::version);
      if (version.isEmpty() || version.get() == DatabaseSchema.VERSION) {
        return;
      }
      if (version.get() != PREVIOUS_VERSION) {
        throw new StartupProblem(DatabaseSchema.MISMATCH);
      }
      requireDistinctNames(readOnly(DatabaseMigration::duplicateNames));
      // ファイルを書き換えるのは、ほかの処理が開いていないときだけ
      requireNotOpen();
      migrate();
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }

  /** 前の移し替えが途中で止まっていたとき。終わっていれば控えを消し、終わっていなければ控えで元に戻す。 */
  private void recoverFromBackup() throws IOException {
    requireNotOpen();
    if (readableVersion().filter(found -> found == DatabaseSchema.VERSION).isEmpty()) {
      copyFully(backup, file);
    }
    removeBackup();
  }

  /** 形の番号。ファイルを読めなければ、ない。 */
  private Optional<Integer> readableVersion() {
    try {
      return readOnly(DatabaseMigration::version);
    } catch (StartupProblem unreadable) {
      return Optional.empty();
    }
  }

  private void migrate() throws IOException {
    copyFully(file, backup);
    try (Connection connection = open(false);
        Statement statement = connection.createStatement()) {
      for (int step = 0; step < STEPS; step++) {
        beforeStep.accept(step);
        statement.execute(COMMANDS.get(step));
      }
    } catch (SQLException | RuntimeException failure) {
      copyFully(backup, file);
      removeBackup();
      throw new StartupProblem(
          "データを新しい形に移す途中で失敗したため、元のデータに戻しました。もう一度起動してください。" + "続けて失敗するときは、動作の記録を見てください。", failure);
    }
    removeBackup();
  }

  /** 書きかけの名前に写し、ディスクに渡し終えてから、名前の変更で置き換える。 */
  private void copyFully(Path from, Path to) throws IOException {
    Files.copy(from, partial, StandardCopyOption.REPLACE_EXISTING);
    try (FileChannel channel = FileChannel.open(partial, StandardOpenOption.WRITE)) {
      channel.force(true);
    }
    Files.move(partial, to, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
  }

  private void removeBackup() {
    try {
      Files.deleteIfExists(backup);
    } catch (IOException failure) {
      throw new StartupProblem("移し替えの控え " + backup + " を消せません。このファイルを消してから、もう一度起動してください。", failure);
    }
  }

  /** ほかの処理がファイルを開いていれば、鍵を取れない。 */
  private void requireNotOpen() throws IOException {
    try (FileChannel channel = FileChannel.open(file, StandardOpenOption.WRITE);
        FileLock lock = channel.tryLock()) {
      if (lock == null) {
        throw notClosed();
      }
    } catch (OverlappingFileLockException held) {
      throw notClosed();
    }
  }

  private static StartupProblem notClosed() {
    return new StartupProblem("データのファイルを、ほかのアプリが開いています。アプリを止めてから動かしてください。");
  }

  private static void requireDistinctNames(List<String> duplicates) {
    if (!duplicates.isEmpty()) {
      throw new StartupProblem(
          "同じ名前の花材があるため、データを新しい形に移せません。花材の名前"
              + duplicates.stream().map(name -> "「" + name + "」").collect(Collectors.joining())
              + "が重なっています。アプリの前の版で名前を直すか、"
              + "リポジトリの最上位で npx gulp bouquet:reset を動かして作り直してください（今のデータは消えます）。");
    }
  }

  private <T> T readOnly(SqlReader<T> reader) {
    try (Connection connection = open(true)) {
      return reader.read(connection);
    } catch (SQLException failure) {
      if (failure.getErrorCode() == FILE_ALREADY_OPEN) {
        throw notClosed();
      }
      throw new StartupProblem("データのファイルを読めません。動作の記録を見てください。", failure);
    }
  }

  /** 1 本だけのつなぎ。読むだけのときは、ファイルのバイトを変えない。ないファイルは作らない。 */
  private Connection open(boolean readOnly) throws SQLException {
    String url =
        "jdbc:h2:file:"
            + location
            + ";IFEXISTS=TRUE;TRACE_LEVEL_FILE=0;TRACE_LEVEL_SYSTEM_OUT=0"
            + (readOnly ? ";ACCESS_MODE_DATA=r" : "");
    return DriverManager.getConnection(url, "sa", "");
  }

  /** 形の番号。形の番号の表がないか、番号が 1 つでなければ、ない。 */
  private static Optional<Integer> version(Connection connection) throws SQLException {
    try (Statement statement = connection.createStatement();
        ResultSet tables =
            statement.executeQuery(
                "SELECT COUNT(*) FROM information_schema.tables"
                    + " WHERE table_schema = 'PUBLIC' AND LOWER(table_name) = 'schema_version'")) {
      tables.next();
      if (tables.getInt(1) == 0) {
        return Optional.empty();
      }
    }
    List<Integer> versions = new ArrayList<>();
    try (Statement statement = connection.createStatement();
        ResultSet rows = statement.executeQuery("SELECT version FROM schema_version")) {
      while (rows.next()) {
        versions.add(rows.getInt(1));
      }
    }
    return versions.size() == 1 ? Optional.of(versions.getFirst()) : Optional.empty();
  }

  /** 前後の空白（全角を含む）を除いて同じ名前の花材。登録した順。 */
  private static List<String> duplicateNames(Connection connection) throws SQLException {
    Map<String, Integer> counts = new LinkedHashMap<>();
    try (Statement statement = connection.createStatement();
        ResultSet rows =
            statement.executeQuery("SELECT name FROM material ORDER BY registered_order")) {
      while (rows.next()) {
        counts.merge(InputText.strip(rows.getString(1)), 1, Integer::sum);
      }
    }
    return counts.entrySet().stream()
        .filter(entry -> entry.getValue() > 1)
        .map(Map.Entry::getKey)
        .toList();
  }

  /** つなぎから読むもの。 */
  @FunctionalInterface
  private interface SqlReader<T> {
    T read(Connection connection) throws SQLException;
  }
}
