package bouquet.catalog;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 写真のファイルの置き場所（ADR-004）。業務データとは別の場所で、この部品だけが触る。
 *
 * <p>1 枚に、大きい写真と小さい写真の 2 つのファイルが付く。番号は保存場所から読んだものか、この仕組みが作ったものだけを渡す。
 */
@Component
class PhotoDirectory {
  private static final String SMALL = "-small.jpg";

  /** 書き終えるまでの仮の名前の終わり。途中で切れたものが、写真として見えないようにする。 */
  private static final String UNFINISHED = ".tmp";

  private static final Pattern NAME =
      Pattern.compile("([0-9a-f]{32})(-small)?\\.(jpg|png)(\\.tmp)?");

  private final Path directory;

  PhotoDirectory(@Value("${bouquet.photo-directory}") Path directory) {
    this.directory = directory;
  }

  /** 場所がなければ作り、書けることを確かめる。 */
  void prepare() throws IOException {
    Files.createDirectories(directory);
    Files.delete(Files.createTempFile(directory, "check", UNFINISHED));
  }

  /** 2 つのファイルを置く。大きい写真が見えるときには、小さい写真もそろっている。 */
  void store(String photoId, ShrunkPhoto photo) throws IOException {
    write(photoId + SMALL, photo.small());
    write(photoId + photo.format().extension(), photo.large());
  }

  /** 機器に書き終えてから、正しい名前に変える。 */
  private void write(String name, PhotoFile photo) throws IOException {
    var target = directory.resolve(name);
    if (Files.exists(target)) {
      throw new IOException("同じ番号の写真があります。");
    }
    var unfinished = directory.resolve(name + UNFINISHED);
    try {
      try (var channel =
          FileChannel.open(unfinished, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
        var bytes = ByteBuffer.wrap(photo.toBytes());
        while (bytes.hasRemaining()) {
          channel.write(bytes);
        }
        channel.force(true);
      }
      Files.move(unfinished, target, StandardCopyOption.ATOMIC_MOVE);
    } catch (IOException e) {
      deleteQuietly(unfinished, e);
      throw e;
    }
  }

  /** 空きがないときに、書きかけを残さない。消せなければ、31 日後の片付けが消す。 */
  private static void deleteQuietly(Path file, IOException failure) {
    try {
      Files.deleteIfExists(file);
    } catch (IOException e) {
      failure.addSuppressed(e);
    }
  }

  /** 中身を読む。なければ NoSuchFileException になる。 */
  PhotoFile read(String photoId, PhotoFormat format, PhotoSize size) throws IOException {
    var name = photoId + (size == PhotoSize.SMALL ? SMALL : format.extension());
    return new PhotoFile(Files.readAllBytes(directory.resolve(name)));
  }

  /** 大きい写真と小さい写真の両方のファイルがあるか。 */
  boolean isComplete(String photoId) {
    var large =
        Files.isRegularFile(directory.resolve(photoId + ".jpg"))
            || Files.isRegularFile(directory.resolve(photoId + ".png"));
    return large && Files.isRegularFile(directory.resolve(photoId + SMALL));
  }

  /** 1 枚の写真のファイルを、書きかけも含めてすべて消す。もうなければ何もしない。 */
  void delete(String photoId) throws IOException {
    for (var ending : List.of(".jpg", ".png", SMALL)) {
      Files.deleteIfExists(directory.resolve(photoId + ending));
      Files.deleteIfExists(directory.resolve(photoId + ending + UNFINISHED));
    }
  }

  /** 決めた時刻ちょうどまでに書かれたファイルがある、写真の番号。 */
  Set<String> findWrittenUntil(Instant time) throws IOException {
    var photoIds = new HashSet<String>();
    try (var files = Files.newDirectoryStream(directory)) {
      for (var file : files) {
        var name = NAME.matcher(file.getFileName().toString());
        if (name.matches() && !Files.getLastModifiedTime(file).toInstant().isAfter(time)) {
          photoIds.add(name.group(1));
        }
      }
    }
    return photoIds;
  }
}
