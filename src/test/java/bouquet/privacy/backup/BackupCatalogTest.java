package bouquet.privacy.backup;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@Tag("u8")
@DisplayName("控えの一覧の読み取りと 30 日の消去（BR49.1、BR49.2、NFR9.17、NFR14.14、NFR7.48）")
class BackupCatalogTest {
  private static final Instant NOW = Instant.parse("2026-12-26T17:30:00Z");
  private static final LocalDate TODAY = LocalDate.of(2026, 12, 27);

  @TempDir private Path directory;

  private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);

  private void backup(String name, String kind, String createdOn) throws IOException {
    Files.writeString(directory.resolve(name), "dump");
    var manifest =
        new BackupManifest(
            name,
            kind,
            createdOn + "T01:00:00Z",
            createdOn,
            "v",
            8,
            1,
            2,
            3,
            4,
            5,
            "sha256:" + "0".repeat(64),
            4);
    Files.writeString(directory.resolve(BackupNamesAccess.manifest(name)), manifest.toJson());
  }

  private BackupCatalog catalog() {
    return new BackupCatalog(directory, clock);
  }

  @Test
  @DisplayName("一覧のある控えは一覧の値、一覧のない古い控えは名前の日付で、LEGACY として返す。新しい順")
  void listsWithAndWithoutManifest() throws IOException {
    backup("bouquet-20261226-020000.dump", "daily", "2026-12-26");
    Files.writeString(directory.resolve("bouquet-20261225-110642.dump"), "old");

    var entries = catalog().list();

    assertThat(entries)
        .extracting(BackupEntry::name)
        .containsExactly("bouquet-20261226-020000.dump", "bouquet-20261225-110642.dump");
    assertThat(entries.get(0).legacy()).isFalse();
    assertThat(entries.get(0).kind()).isEqualTo("daily");
    assertThat(entries.get(1).legacy()).isTrue();
    assertThat(entries.get(1).createdOn()).isEqualTo(LocalDate.of(2026, 12, 25));
  }

  @Test
  @DisplayName("書きかけ、孤立した一覧、manual- の古い写し、知らない名前は出さない")
  void hidesPartialOrphanAndManual() throws IOException {
    backup("bouquet-20261226-020000.dump", "daily", "2026-12-26");
    Files.writeString(directory.resolve("bouquet-20261226-030000.dump.partial"), "x");
    Files.writeString(directory.resolve("bouquet-20261226-030000.dump.json.tmp"), "x");
    Files.writeString(directory.resolve("bouquet-20261224-030000.dump.json"), "{}");
    Files.writeString(directory.resolve("manual-20261001.dump"), "x");
    Files.writeString(directory.resolve("notes.txt"), "x");

    assertThat(catalog().list())
        .extracting(BackupEntry::name)
        .containsExactly("bouquet-20261226-020000.dump");
  }

  @Test
  @DisplayName("壊れた一覧は、名前の日付で LEGACY として扱う")
  void brokenManifestIsLegacy() throws IOException {
    Files.writeString(directory.resolve("bouquet-20261226-020000.dump"), "x");
    Files.writeString(directory.resolve("bouquet-20261226-020000.dump.json"), "not json");

    assertThat(catalog().list())
        .singleElement()
        .satisfies(entry -> assertThat(entry.legacy()).isTrue());
  }

  @Test
  @DisplayName("置き場所がなければ、読めた（空）として返す。読めなければ readable は false")
  void missingDirectoryIsEmpty() {
    assertThat(new BackupCatalog(directory.resolve("none"), clock).kept().readable()).isTrue();
    assertThat(new BackupCatalog(directory.resolve("none"), clock).list()).isEmpty();
  }

  @Test
  @DisplayName("名前の確かめ: 形の違う名前、パスの区切り、存在しない控えは、見つけない")
  void findRejectsBadNames() throws IOException {
    backup("bouquet-20261226-020000.dump", "daily", "2026-12-26");

    assertThat(catalog().find("bouquet-20261226-020000.dump")).isPresent();
    assertThat(catalog().find("../bouquet-20261226-020000.dump")).isEmpty();
    assertThat(catalog().find("/etc/passwd")).isEmpty();
    assertThat(catalog().find("bouquet-20990101-000000.dump")).isEmpty();
    assertThat(catalog().find(null)).isEmpty();
  }

  @Test
  @DisplayName("30 日たった控えを、種類を問わず消す（12 月 1 日のものは 12 月 31 日に消え、30 日までは残る）")
  void removesAfterThirtyDays() throws IOException {
    backup("bouquet-20261201-020000.dump", "daily", "2026-12-01");
    backup("bouquet-20261202-020000.dump", "upgrade", "2026-12-02");
    backup("bouquet-20261128-020000.dump", "manual", "2026-11-28");
    backup("bouquet-20261125-020000.dump", "before-restore", "2026-11-25");
    Files.writeString(directory.resolve("bouquet-20261120-110642.dump"), "legacy");
    Files.writeString(directory.resolve("manual-20261001.dump"), "keep me");

    var result = new BackupCleanup(catalog()).run(LocalDate.of(2026, 12, 31));

    assertThat(result.deleted())
        .containsExactlyInAnyOrder(
            "bouquet-20261201-020000.dump",
            "bouquet-20261128-020000.dump",
            "bouquet-20261125-020000.dump",
            "bouquet-20261120-110642.dump");
    assertThat(result.failed()).isEmpty();
    assertThat(directory.resolve("bouquet-20261202-020000.dump")).exists();
    assertThat(directory.resolve("bouquet-20261202-020000.dump.json")).exists();
    assertThat(directory.resolve("bouquet-20261201-020000.dump.json")).doesNotExist();
    assertThat(directory.resolve("manual-20261001.dump")).exists();
  }

  @Test
  @DisplayName("30 日の前日までは消さない")
  void keepsUntilThirtyDays() throws IOException {
    backup("bouquet-20261201-020000.dump", "daily", "2026-12-01");

    var result = new BackupCleanup(catalog()).run(LocalDate.of(2026, 12, 30));

    assertThat(result.deleted()).isEmpty();
  }

  @Test
  @DisplayName("消せなかったものは残し、失敗として返す。残った控えは求めの記録の判定に入る")
  void keepsWhatCannotBeDeleted() throws IOException {
    backup("bouquet-20261101-020000.dump", "daily", "2026-11-01");
    var stuck = directory.resolve("bouquet-20261101-020000.dump");
    var other = directory.resolve("bouquet-20261102-020000.dump");
    Files.writeString(other, "x");
    Files.setLastModifiedTime(other, FileTime.from(Instant.parse("2026-11-02T01:00:00Z")));
    Files.setPosixFilePermissions(
        directory,
        java.util.Set.of(
            java.nio.file.attribute.PosixFilePermission.OWNER_READ,
            java.nio.file.attribute.PosixFilePermission.OWNER_EXECUTE));
    try {
      var result = new BackupCleanup(catalog()).run(LocalDate.of(2026, 12, 31));

      assertThat(result.failed())
          .containsExactlyInAnyOrder(
              "bouquet-20261101-020000.dump", "bouquet-20261102-020000.dump");
      assertThat(stuck).exists();
      assertThat(catalog().kept().createdAt()).hasSize(2);
    } finally {
      Files.setPosixFilePermissions(
          directory,
          java.util.Set.of(
              java.nio.file.attribute.PosixFilePermission.OWNER_READ,
              java.nio.file.attribute.PosixFilePermission.OWNER_WRITE,
              java.nio.file.attribute.PosixFilePermission.OWNER_EXECUTE));
    }
  }

  private static final class BackupNamesAccess {
    static String manifest(String name) {
      return bouquet.privacy.calculation.BackupNames.manifestNameOf(name);
    }
  }

  @Test
  @DisplayName("一覧の作った日時を、求めの記録の判定に渡す")
  void keptBackupsCarryCreationTimes() throws IOException {
    backup("bouquet-20261226-020000.dump", "daily", "2026-12-26");

    var kept = catalog().kept();

    assertThat(kept.readable()).isTrue();
    assertThat(kept.createdAt()).isEqualTo(List.of(Instant.parse("2026-12-26T01:00:00Z")));
    assertThat(TODAY).isNotNull();
  }
}
