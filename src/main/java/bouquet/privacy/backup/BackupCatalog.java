package bouquet.privacy.backup;

import bouquet.privacy.calculation.BackupNames;
import bouquet.privacy.calculation.BackupRetention;
import bouquet.privacy.calculation.KeptBackups;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 控えの一覧の読み取り。決めた形の名前の控えだけを返す。書きかけ、孤立した一覧、manual- の古い写し、知らない名前は出さない（NFR9.15）。
 *
 * <p>一覧のない古い控えは、名前の日付で返す（戻せるが、件数の確かめを省いて警告する）。
 */
@Component
public class BackupCatalog {
  private static final java.util.regex.Pattern NAME_TIME =
      java.util.regex.Pattern.compile("bouquet-([0-9]{8})-([0-9]{6})");

  private final Path directory;
  private final Clock clock;

  @Autowired
  BackupCatalog(@Value("${bouquet.backup.directory:backups}") Path directory, Clock clock) {
    this.directory = directory;
    this.clock = clock;
  }

  public Path directory() {
    return directory;
  }

  /** 新しい順の一覧。置き場所を読めなければ空。 */
  public List<BackupEntry> list() {
    return read().orElse(List.of());
  }

  /** 名前で探す。形の違う名前、パスの区切りを含む名前、ない控えは空。 */
  public Optional<BackupEntry> find(@Nullable String name) {
    if (!BackupNames.isValid(name)) {
      return Optional.empty();
    }
    return list().stream().filter(entry -> entry.name().equals(name)).findFirst();
  }

  /** 求めの記録を消してよいかの判定に渡す、残っている控えの様子。 */
  public KeptBackups kept() {
    return read()
        .map(
            entries -> new KeptBackups(true, entries.stream().map(BackupEntry::createdAt).toList()))
        .orElse(new KeptBackups(false, List.of()));
  }

  private Optional<List<BackupEntry>> read() {
    if (!Files.isDirectory(directory)) {
      return Files.exists(directory) ? Optional.empty() : Optional.of(List.of());
    }
    try (Stream<Path> files = Files.list(directory)) {
      var entries =
          files
              .filter(file -> BackupNames.isValid(file.getFileName().toString()))
              .filter(Files::isRegularFile)
              .map(this::entryOf)
              .flatMap(Optional::stream)
              .sorted(
                  Comparator.comparing(BackupEntry::createdAt)
                      .thenComparing(BackupEntry::name)
                      .reversed())
              .toList();
      return Optional.of(entries);
    } catch (IOException | java.io.UncheckedIOException e) {
      return Optional.empty();
    }
  }

  private Optional<BackupEntry> entryOf(Path file) {
    var name = file.getFileName().toString();
    try {
      var modified = Files.getLastModifiedTime(file).toInstant();
      var size = Files.size(file);
      var manifest = readManifest(name);
      if (manifest.isPresent()) {
        var found = manifest.get();
        var createdAt = java.time.Instant.parse(found.createdAt());
        return Optional.of(
            new BackupEntry(
                name,
                found.kind(),
                java.time.LocalDate.parse(found.createdOn()),
                createdAt,
                found,
                size));
      }
      var createdOn = BackupRetention.createdOn(BackupNames.dateOf(name), name, modified);
      return Optional.of(
          new BackupEntry(name, "unknown", createdOn, instantFromName(name, modified), null, size));
    } catch (IOException e) {
      return Optional.empty();
    }
  }

  /** 一覧のない控えの作った時刻は、名前の日時（日本時間）。読めなければ更新日時。 */
  private static java.time.Instant instantFromName(String name, java.time.Instant modified) {
    var matcher = NAME_TIME.matcher(name);
    if (!matcher.find()) {
      return modified;
    }
    try {
      return java.time.LocalDateTime.parse(
              matcher.group(1) + matcher.group(2),
              java.time.format.DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
          .atZone(java.time.ZoneId.of("Asia/Tokyo"))
          .toInstant();
    } catch (java.time.format.DateTimeParseException e) {
      return modified;
    }
  }

  private Optional<BackupManifest> readManifest(String name) {
    var path = directory.resolve(BackupNames.manifestNameOf(name));
    try {
      if (!Files.isRegularFile(path)) {
        return Optional.empty();
      }
      var parsed = BackupManifest.parse(Files.readString(path, StandardCharsets.UTF_8));
      return parsed
          .filter(manifest -> manifest.name().equals(name))
          .filter(BackupCatalog::isReadable);
    } catch (IOException e) {
      return Optional.empty();
    }
  }

  private static boolean isReadable(BackupManifest manifest) {
    try {
      java.time.Instant.parse(manifest.createdAt());
      java.time.LocalDate.parse(manifest.createdOn());
      return true;
    } catch (java.time.format.DateTimeParseException e) {
      return false;
    }
  }

  Clock clock() {
    return clock;
  }
}
