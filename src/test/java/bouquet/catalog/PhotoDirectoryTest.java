package bouquet.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bouquet.testing.Pictures;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@Tag("u2")
@DisplayName("写真のファイルの置き場所（BR9.3、BR9.5、NFR9.5、NFR9.6）")
class PhotoDirectoryTest {
  private static final String ID = "0123456789abcdef0123456789abcdef";
  private static final String OTHER = "fedcba9876543210fedcba9876543210";
  private static final ShrunkPhoto PNG =
      new ShrunkPhoto(PhotoFormat.PNG, file("large"), file("small"));
  private static final ShrunkPhoto JPEG =
      new ShrunkPhoto(PhotoFormat.JPEG, file("large"), file("small"));

  @TempDir private Path parent;
  private Path path;
  private PhotoDirectory directory;

  @BeforeEach
  void prepare() throws IOException {
    path = parent.resolve("photos");
    directory = new PhotoDirectory(path);
    directory.prepare();
  }

  @AfterEach
  void restorePermissions() throws IOException {
    Files.setPosixFilePermissions(path, PosixFilePermissions.fromString("rwx------"));
  }

  @Test
  @DisplayName("大きい写真と小さい写真を、番号と形式の名前で置き、読み出す")
  void storesAndReads() throws IOException {
    directory.store(ID, PNG);
    directory.store(OTHER, JPEG);

    assertThat(names())
        .containsExactly(ID + "-small.jpg", ID + ".png", OTHER + "-small.jpg", OTHER + ".jpg");
    assertThat(directory.read(ID, PhotoFormat.PNG, PhotoSize.LARGE).toBytes())
        .isEqualTo(Pictures.ascii("large"));
    assertThat(directory.read(ID, PhotoFormat.PNG, PhotoSize.SMALL).toBytes())
        .isEqualTo(Pictures.ascii("small"));
  }

  @Test
  @DisplayName("同じ番号の中身は書き換えない。置けなかったときは、途中のものを残さない")
  void neverOverwrites() throws IOException {
    directory.store(ID, JPEG);
    var other = new ShrunkPhoto(PhotoFormat.JPEG, file("other"), file("other"));

    assertThatThrownBy(() -> directory.store(ID, other)).isInstanceOf(IOException.class);

    assertThat(directory.read(ID, PhotoFormat.JPEG, PhotoSize.LARGE).toBytes())
        .isEqualTo(Pictures.ascii("large"));
    assertThat(names()).containsExactly(ID + "-small.jpg", ID + ".jpg");
  }

  @Test
  @DisplayName("書けない場所なら失敗を返す。中身がないときと読めないときも失敗にする")
  void reportsFailures() throws IOException {
    directory.store(ID, JPEG);
    Files.setPosixFilePermissions(path, PosixFilePermissions.fromString("r-x------"));

    assertThatThrownBy(() -> directory.store(OTHER, JPEG)).isInstanceOf(IOException.class);
    assertThatThrownBy(directory::prepare).isInstanceOf(IOException.class);
    assertThatThrownBy(() -> directory.read(OTHER, PhotoFormat.JPEG, PhotoSize.LARGE))
        .isInstanceOf(NoSuchFileException.class);
  }

  @Test
  @DisplayName("消すときは、2 つのファイルと書きかけを一緒に消す。もうなければ何もしない")
  void deletesTogether() throws IOException {
    directory.store(ID, PNG);
    directory.store(OTHER, JPEG);
    Files.writeString(path.resolve(ID + ".png.tmp"), "途中");

    directory.delete(ID);
    directory.delete(ID);

    assertThat(names()).containsExactly(OTHER + "-small.jpg", OTHER + ".jpg");
  }

  @Test
  @DisplayName("決めた時刻ちょうどまでに書かれた写真の番号を返す。書きかけも含め、関係のないファイルは見ない")
  void findsOldFiles() throws IOException {
    var limit = Instant.parse("2026-04-01T00:00:00Z");
    write(ID + ".jpg", limit);
    write(ID + "-small.jpg", limit);
    write(OTHER + ".png.tmp", limit.minusSeconds(1));
    write("0000000000000000000000000000000a.jpg", limit.plusMillis(1));
    write("memo.txt", limit.minusSeconds(1));
    write("ABCDEF6789abcdef0123456789abcdef.jpg", limit.minusSeconds(1));

    assertThat(directory.findWrittenUntil(limit)).containsExactlyInAnyOrder(ID, OTHER);
  }

  private void write(String name, Instant time) throws IOException {
    var file = Files.writeString(path.resolve(name), "x");
    Files.setLastModifiedTime(file, FileTime.from(time));
  }

  private List<String> names() throws IOException {
    try (var files = Files.list(path)) {
      return files.map(file -> file.getFileName().toString()).sorted().toList();
    }
  }

  private static PhotoFile file(String text) {
    return new PhotoFile(Pictures.ascii(text));
  }
}
