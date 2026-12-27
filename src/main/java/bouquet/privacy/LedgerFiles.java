package bouquet.privacy;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.FileAttribute;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 求めの記録のファイルの書き方と読み方を、1 か所に集める（BR47.1、NFR7.45）。
 *
 * <p>書いた内容が保管場所に確かに残ってから、次へ進む。追記は、書き出し（force）と読み戻しまで行う。印と記録は、一時のファイルに書いて 名前を替える。ディレクトリは 0700、ファイルは
 * 0600。
 */
@Component
class LedgerFiles {
  /** 1 つのファイルの大きさの上限。1 つの求めは 4 行以内で、1 行は 200 バイト前後。 */
  static final int MAX_FILE_BYTES = 1024;

  private static final boolean POSIX =
      FileSystems.getDefault().supportedFileAttributeViews().contains("posix");

  private static final FileAttribute<?> DIRECTORY_MODE =
      PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------"));
  private static final FileAttribute<?> FILE_MODE =
      PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------"));

  private final LedgerIo io;
  private final Path root;

  LedgerFiles(LedgerIo io, @Value("${bouquet.ledger.directory:ledger}") String directory) {
    this.io = io;
    this.root = Path.of(directory);
  }

  Path root() {
    return root;
  }

  /** ledger/ と ledger/erasure/ を、なければ 0700 で作る。 */
  void ensureDirectories() {
    try {
      createDirectory(root);
      createDirectory(root.resolve("erasure"));
    } catch (IOException e) {
      throw new LedgerWriteException("求めの記録の置き場所を作れません。", e);
    }
  }

  private static void createDirectory(Path directory) throws IOException {
    if (Files.isDirectory(directory)) {
      return;
    }
    if (POSIX) {
      Files.createDirectories(directory, DIRECTORY_MODE);
    } else {
      Files.createDirectories(directory);
    }
  }

  /**
   * 1 行を足す。書いた内容が残るまで確かめる。
   *
   * <p>前の書き込みが途中で止まっていれば、最後の改行まで切り詰めてから足す。どこかで失敗したら、可能なら元の長さに戻し、書いていないものとして断る。
   */
  void append(Path file, String line) {
    var data = (line + "\n").getBytes(StandardCharsets.UTF_8);
    long previous = 0;
    var isNew = !Files.exists(file);
    try {
      if (!isNew) {
        previous = truncateTornTail(file);
      }
      try (var channel = open(file, isNew)) {
        try {
          channel.position(previous);
          writeFully(channel, data);
          io.force(channel);
          if (isNew) {
            io.forceDirectory(file.getParent());
          }
          verify(channel, previous, data);
        } catch (IOException | RuntimeException e) {
          restoreLength(channel, previous);
          throw e;
        }
      }
    } catch (IOException | RuntimeException e) {
      if (isNew) {
        deleteQuietly(file);
      }
      throw new LedgerWriteException("求めの記録に書けませんでした。", e);
    }
  }

  private FileChannel open(Path file, boolean isNew) throws IOException {
    if (isNew) {
      return POSIX
          ? FileChannel.open(
              file,
              new java.util.HashSet<>(
                  Arrays.asList(
                      StandardOpenOption.CREATE_NEW,
                      StandardOpenOption.WRITE,
                      StandardOpenOption.READ)),
              FILE_MODE)
          : FileChannel.open(
              file,
              StandardOpenOption.CREATE_NEW,
              StandardOpenOption.WRITE,
              StandardOpenOption.READ);
    }
    return FileChannel.open(file, StandardOpenOption.WRITE, StandardOpenOption.READ);
  }

  private void writeFully(FileChannel channel, byte[] data) throws IOException {
    var buffer = ByteBuffer.wrap(data);
    while (buffer.hasRemaining()) {
      io.write(channel, buffer);
    }
  }

  /** 書いた位置から読み戻して、同じ内容か確かめる。 */
  private static void verify(FileChannel channel, long position, byte[] expected)
      throws IOException {
    var actual = ByteBuffer.allocate(expected.length);
    while (actual.hasRemaining()) {
      if (channel.read(actual, position + actual.position()) < 0) {
        break;
      }
    }
    if (!Arrays.equals(actual.array(), expected)) {
      throw new IOException("書いた内容を読み戻せませんでした。");
    }
  }

  private static void restoreLength(FileChannel channel, long length) {
    try {
      channel.truncate(length);
    } catch (IOException | RuntimeException ignored) {
      // 戻せなければ、次に書くときの、最後の行の壊れの扱いに任せる。
    }
  }

  private static void deleteQuietly(Path file) {
    try {
      Files.deleteIfExists(file);
    } catch (IOException ignored) {
      // 空のファイルが残っても、空の記録として読める。
    }
  }

  /** 末尾が改行で終わらないとき、最後の改行まで切り詰める。残した長さを返す。 */
  private static long truncateTornTail(Path file) throws IOException {
    var bytes = Files.readAllBytes(file);
    if (bytes.length == 0 || bytes[bytes.length - 1] == '\n') {
      return bytes.length;
    }
    var keep = 0;
    for (var i = bytes.length - 1; i >= 0; i--) {
      if (bytes[i] == '\n') {
        keep = i + 1;
        break;
      }
    }
    try (var channel = FileChannel.open(file, StandardOpenOption.WRITE)) {
      channel.truncate(keep);
    }
    return keep;
  }

  /** ファイルを行に分ける。なければ空。最後が改行で終わるかも返す。 */
  Optional<Text> read(Path file) {
    try {
      var bytes = Files.readAllBytes(file);
      var text = new String(bytes, StandardCharsets.UTF_8);
      var endsWithNewline = bytes.length > 0 && bytes[bytes.length - 1] == '\n';
      var lines = text.isEmpty() ? List.<String>of() : Arrays.asList(text.split("\n", -1));
      var trimmed =
          lines.isEmpty() || !lines.getLast().isEmpty()
              ? lines
              : lines.subList(0, lines.size() - 1);
      return Optional.of(new Text(List.copyOf(trimmed), endsWithNewline, bytes.length));
    } catch (NoSuchFileException e) {
      return Optional.empty();
    } catch (IOException e) {
      throw new LedgerWriteException("求めの記録を読めません。", e);
    }
  }

  /** 読んだ内容。 */
  record Text(List<String> lines, boolean endsWithNewline, int size) {}

  /** 一時のファイルに書いて書き出し、名前を替える（途中の状態を残さない）。 */
  void atomicReplace(Path target, String content) {
    var temporary = target.resolveSibling(target.getFileName() + ".tmp");
    try {
      try (var channel =
          POSIX
              ? FileChannel.open(
                  temporary,
                  new java.util.HashSet<>(
                      Arrays.asList(
                          StandardOpenOption.CREATE,
                          StandardOpenOption.TRUNCATE_EXISTING,
                          StandardOpenOption.WRITE)),
                  FILE_MODE)
              : FileChannel.open(
                  temporary,
                  StandardOpenOption.CREATE,
                  StandardOpenOption.TRUNCATE_EXISTING,
                  StandardOpenOption.WRITE)) {
        writeFully(channel, content.getBytes(StandardCharsets.UTF_8));
        io.force(channel);
      }
      try {
        Files.move(
            temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
      } catch (AtomicMoveNotSupportedException e) {
        Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
      }
      io.forceDirectory(target.getParent());
    } catch (IOException | RuntimeException e) {
      deleteQuietly(temporary);
      throw new LedgerWriteException("求めの記録に書けませんでした。", e);
    }
  }

  /** ファイルを消し、ディレクトリを書き出す。なければ何もしない。 */
  void delete(Path file) {
    try {
      if (Files.deleteIfExists(file)) {
        io.forceDirectory(file.getParent());
      }
    } catch (IOException | RuntimeException e) {
      throw new LedgerWriteException("求めの記録を消せませんでした。", e);
    }
  }

  /** 書きかけの *.tmp が残っていれば消す（起動のとき）。 */
  void deleteLeftovers() {
    try (Stream<Path> children = Files.list(root)) {
      for (var path : children.toList()) {
        if (path.getFileName().toString().endsWith(".tmp")) {
          deleteQuietly(path);
        }
      }
    } catch (IOException e) {
      // 置き場所がなければ、残りもない。
    }
  }

  /** 起動のときの書き込みの確かめ。ledger/.probe に書いて、読み戻し、消す。書けなければ false。 */
  boolean probe() {
    var probe = root.resolve(".probe");
    try {
      ensureDirectories();
      deleteQuietly(probe);
      append(probe, "probe");
      var text = read(probe);
      delete(probe);
      return text.isPresent() && text.get().lines().equals(List.of("probe"));
    } catch (LedgerWriteException e) {
      return false;
    }
  }
}
