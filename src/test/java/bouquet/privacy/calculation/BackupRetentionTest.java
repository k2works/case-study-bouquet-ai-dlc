package bouquet.privacy.calculation;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u8")
@DisplayName("控えを消す日（BR49.2）")
class BackupRetentionTest {
  @Test
  @DisplayName("12 月 1 日に作った控えは、12 月 31 日に消え、12 月 30 日までは残る")
  void thirtyDays() {
    var created = LocalDate.of(2026, 12, 1);

    assertThat(BackupRetention.isDue(created, LocalDate.of(2026, 12, 30))).isFalse();
    assertThat(BackupRetention.isDue(created, LocalDate.of(2026, 12, 31))).isTrue();
    assertThat(BackupRetention.isDue(created, LocalDate.of(2027, 3, 1))).isTrue();
    assertThat(BackupRetention.isDue(created, created)).isFalse();
  }

  @Test
  @DisplayName("作った日は、一覧の日付、なければ名前の日付、それもなければ更新日時（日本時間）で読む")
  void readsTheCreatedDate() {
    var modified = Instant.parse("2026-12-24T16:00:00Z"); // 日本時間 12-25 01:00
    var manifestDate = Optional.of(LocalDate.of(2026, 12, 20));

    assertThat(BackupRetention.createdOn(manifestDate, "bouquet-20261226-020506.dump", modified))
        .isEqualTo(LocalDate.of(2026, 12, 20));
    assertThat(
            BackupRetention.createdOn(Optional.empty(), "bouquet-20261226-020506.dump", modified))
        .isEqualTo(LocalDate.of(2026, 12, 26));
    assertThat(BackupRetention.createdOn(Optional.empty(), "bouquet-weird.dump", modified))
        .isEqualTo(LocalDate.of(2026, 12, 25));
  }

  @Test
  @DisplayName("種類（daily、upgrade、manual、before-restore）を問わず、同じ 30 日")
  void kindDoesNotMatter() {
    for (var kind : BackupRetention.KINDS) {
      assertThat(BackupRetention.isDue(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 12, 1)))
          .as(kind)
          .isTrue();
    }
    assertThat(BackupRetention.KINDS)
        .containsExactly("daily", "upgrade", "manual", "before-restore");
  }

  @Test
  @DisplayName("manual- で始まる古い写しと、書きかけは、対象にしない。形の合う控えだけが対象")
  void managedFilesOnly() {
    assertThat(BackupRetention.isManaged("bouquet-20261226-020506.dump")).isTrue();
    assertThat(BackupRetention.isManaged("manual-20261201.dump")).isFalse();
    assertThat(BackupRetention.isManaged("bouquet-20261226-020506.dump.partial")).isFalse();
    assertThat(BackupRetention.isManaged("notes.txt")).isFalse();
  }
}
