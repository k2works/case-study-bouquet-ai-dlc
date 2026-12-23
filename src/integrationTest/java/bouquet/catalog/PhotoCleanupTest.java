package bouquet.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.testing.Fixtures;
import bouquet.testing.Pictures;
import bouquet.testing.TestApp;
import bouquet.testing.TestClock;
import bouquet.testing.TestDatabase;
import bouquet.testing.TestLog;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.simple.JdbcClient;

@Tag("u2")
@DisplayName("使わなくなった写真の片付け（F22、BR9.5、NFR2.6、NFR9.7、NFR10.8）")
class PhotoCleanupTest {
  private static final Instant NOW = Instant.parse("2026-05-02T00:00:00Z");
  private static final Instant LIMIT = NOW.minus(Duration.ofDays(31));
  private static final ShrunkPhoto PHOTO =
      new ShrunkPhoto(
          PhotoFormat.JPEG,
          new PhotoFile(Pictures.ascii("large")),
          new PhotoFile(Pictures.ascii("small")));

  @TempDir private static Path directory;
  @TempDir private static Path logs;

  private static JdbcClient owner;
  private static TestApp app;
  private static PhotoStore store;
  private static PhotoDirectory files;
  private static PhotoCleanup cleanup;

  @BeforeAll
  static void start() {
    var database = TestDatabase.migrated();
    owner = database.asOwner();
    app =
        TestApp.withoutWeb(
            database.app(),
            new TestClock(NOW.toString()),
            "bouquet.photo-directory=" + directory,
            "bouquet.log-directory=" + logs);
    store = app.get(PhotoStore.class);
    files = app.get(PhotoDirectory.class);
    cleanup = app.get(PhotoCleanup.class);
  }

  @AfterAll
  static void stop() {
    app.close();
  }

  @BeforeEach
  void clear() throws IOException {
    Fixtures.clearBusinessData(owner);
    for (var name : names()) {
      Files.delete(directory.resolve(name));
    }
    Fixtures.item(owner, "BA001", 3);
  }

  @Test
  @DisplayName("外れてちょうど 31 日の写真は、中身と情報を消す。31 日たたないものと、付いているものは残す")
  void deletesDetachedPhotos() throws IOException {
    photo("a", LIMIT);
    photo("b", LIMIT.plusMillis(1));
    attachedPhoto("c");

    cleanup.run();

    assertThat(idsInDirectory()).containsExactly(id("b"), id("c"));
    assertThat(store.readExisting(List.of(id("a"), id("b"), id("c"))))
        .containsExactlyInAnyOrder(id("b"), id("c"));
  }

  @Test
  @DisplayName("情報のない中身は、書かれてから 31 日で消す。書きかけのものも消す")
  void deletesFilesWithoutInformation() throws IOException {
    storeFile("a", LIMIT);
    storeFile("b", LIMIT.plusMillis(1));
    Files.writeString(directory.resolve(id("d") + ".png.tmp"), "途中");
    age("d", LIMIT);
    attachedPhoto("c");
    age("c", LIMIT);

    cleanup.run();

    assertThat(idsInDirectory()).containsExactly(id("b"), id("c"));
  }

  @Test
  @DisplayName("中身がもうなくても情報を消し、途中で止まった続きから終える")
  void continuesAfterInterruption() throws IOException {
    photo("a", LIMIT);
    files.delete(id("a"));

    cleanup.run();

    assertThat(store.readExisting(List.of(id("a")))).isEmpty();
  }

  @Test
  @DisplayName("写真の情報を読めないときは、何も消さない")
  void deletesNothingWithoutInformation() throws IOException {
    photo("a", LIMIT);
    storeFile("b", LIMIT);
    owner.sql("REVOKE SELECT ON product_photo FROM bouquet_app").update();
    try {
      cleanup.run();
    } finally {
      owner.sql("GRANT SELECT ON product_photo TO bouquet_app").update();
    }

    assertThat(idsInDirectory()).containsExactly(id("a"), id("b"));
    var line = TestLog.read(logs).last("photo.cleanup-finished");
    assertThat(line.get("level").asString()).isEqualTo("WARN");
  }

  @Test
  @DisplayName("1 枚で失敗しても残りを続け、消した枚数、消せなかった枚数、時間を残し、次の回にもう一度試す")
  void continuesAfterFailure() throws IOException {
    photo("a", LIMIT);
    photo("b", LIMIT);
    storeFile("d", LIMIT);
    // 中身のあるフォルダは消せない。1 枚だけが消せない場面の代わりにする。
    Files.delete(directory.resolve(id("a") + ".jpg"));
    Files.createDirectory(directory.resolve(id("a") + ".jpg"));
    Files.writeString(directory.resolve(id("a") + ".jpg").resolve("x"), "x");

    cleanup.run();

    var line = TestLog.read(logs).last("photo.cleanup-finished");
    assertThat(line.get("level").asString()).isEqualTo("WARN");
    assertThat(line.get("deletedCount").asInt()).isEqualTo(2);
    assertThat(line.get("failedCount").asInt()).isEqualTo(1);
    assertThat(line.get("durationMillis").isNumber()).isTrue();
    assertThat(line.get("requestId").asString()).hasSize(10);
    assertThat(store.readExisting(List.of(id("a"), id("b")))).containsExactly(id("a"));

    Files.delete(directory.resolve(id("a") + ".jpg").resolve("x"));
    cleanup.run();

    assertThat(store.readExisting(List.of(id("a")))).isEmpty();
    assertThat(names()).isEmpty();
    assertThat(TestLog.read(logs).last("photo.cleanup-finished").get("level").asString())
        .isEqualTo("INFO");
  }

  @Test
  @DisplayName("置き場所を読めなくても例外にせず、警告を残す")
  void survivesUnreadableDirectory() throws IOException {
    photo("a", LIMIT);
    Files.setPosixFilePermissions(directory, PosixFilePermissions.fromString("---------"));
    try {
      cleanup.run();
    } finally {
      Files.setPosixFilePermissions(directory, PosixFilePermissions.fromString("rwx------"));
    }

    assertThat(store.readExisting(List.of(id("a")))).containsExactly(id("a"));
    assertThat(TestLog.read(logs).last("photo.cleanup-finished").get("level").asString())
        .isEqualTo("WARN");
  }

  private static String id(String letter) {
    return letter.repeat(32);
  }

  private static void photo(String letter, Instant detachedAt) throws IOException {
    files.store(id(letter), PHOTO);
    store.insertPhoto(id(letter), PhotoFormat.JPEG, LIMIT);
    store.detachPhoto(id(letter), detachedAt);
  }

  private static void attachedPhoto(String letter) throws IOException {
    files.store(id(letter), PHOTO);
    store.insertPhoto(id(letter), PhotoFormat.JPEG, LIMIT);
    Fixtures.product(owner, "P-" + letter.toUpperCase(java.util.Locale.ROOT), "BA001");
    owner.sql("UPDATE product SET photo = :id").param("id", id(letter)).update();
  }

  private static void storeFile(String letter, Instant writtenAt) throws IOException {
    files.store(id(letter), PHOTO);
    age(letter, writtenAt);
  }

  private static void age(String letter, Instant writtenAt) throws IOException {
    for (var name : names()) {
      if (name.startsWith(id(letter))) {
        Files.setLastModifiedTime(directory.resolve(name), FileTime.from(writtenAt));
      }
    }
  }

  private static List<String> idsInDirectory() throws IOException {
    return names().stream().map(name -> name.substring(0, 32)).distinct().toList();
  }

  private static List<String> names() throws IOException {
    try (var found = Files.list(directory)) {
      return found.map(file -> file.getFileName().toString()).sorted().toList();
    }
  }
}
