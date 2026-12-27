package bouquet.privacy.calculation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u8")
@DisplayName("控えの名前の形と読み取り（BR49.1、NFR3.50）")
class BackupNamesTest {
  @Test
  @DisplayName("名前は日本時間の日付と時刻。同じ秒の 2 つ目からは通し番号が付く")
  void buildsNamesInJapanTime() {
    // UTC の 12-25 17:05:06 は、日本時間の 12-26 02:05:06。
    var at = Instant.parse("2026-12-25T17:05:06Z");

    assertThat(BackupNames.nameFor(at, 0)).isEqualTo("bouquet-20261226-020506.dump");
    assertThat(BackupNames.nameFor(at, 1)).isEqualTo("bouquet-20261226-020506-1.dump");
    assertThat(BackupNames.nameFor(at, 12)).isEqualTo("bouquet-20261226-020506-12.dump");
    assertThatThrownBy(() -> BackupNames.nameFor(at, 100))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> BackupNames.nameFor(at, -1))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("正しい形の名前だけを受け付ける")
  void acceptsOnlyTheDecidedShape() {
    assertThat(BackupNames.isValid("bouquet-20261226-020506.dump")).isTrue();
    assertThat(BackupNames.isValid("bouquet-20261226-020506-3.dump")).isTrue();
    assertThat(BackupNames.isValid("bouquet-20261226-020506-99.dump")).isTrue();
    assertThat(BackupNames.isValid("bouquet-20261226-020506-100.dump")).isFalse();
    assertThat(BackupNames.isValid("bouquet-20261226-020506.dump.partial")).isFalse();
    assertThat(BackupNames.isValid("bouquet-20261226-020506.json")).isFalse();
    assertThat(BackupNames.isValid("bouquet-2026-12-26.dump")).isFalse();
    assertThat(BackupNames.isValid("manual-20261226.dump")).isFalse();
  }

  @Test
  @DisplayName("../、絶対のパス、;、$()、改行、128 文字を超える名前、空、null を拒む")
  void refusesDangerousNames() {
    for (var bad :
        new String[] {
          "../bouquet-20261226-020506.dump",
          "/etc/passwd",
          "/app/backups/bouquet-20261226-020506.dump",
          "bouquet-20261226-020506.dump;rm -rf",
          "bouquet-$(id).dump",
          "bouquet-20261226-020506.dump\n",
          "bouquet-20261226-020506.dump\r",
          "bouquet-20261226-020506.dump ",
          "a".repeat(129),
          "",
          null
        }) {
      assertThat(BackupNames.isValid(bad)).as("%s", bad).isFalse();
    }
    assertThat(BackupNames.isValid("bouquet-20261226-020506.dump" + "a".repeat(1))).isFalse();
  }

  @Test
  @DisplayName("名前から、日本時間の日付を読む。読めない名前は空")
  void readsTheDate() {
    assertThat(BackupNames.dateOf("bouquet-20261226-020506.dump"))
        .contains(LocalDate.of(2026, 12, 26));
    assertThat(BackupNames.dateOf("bouquet-20261225-110642.dump"))
        .contains(LocalDate.of(2026, 12, 25));
    assertThat(BackupNames.dateOf("bouquet-20261399-020506.dump")).isEmpty();
    assertThat(BackupNames.dateOf("random.dump")).isEmpty();
    assertThat(BackupNames.dateOf(null)).isEmpty();
  }

  @Test
  @DisplayName("一覧のファイル名は、控えの名前に .json を足したもの。書きかけの名前は別")
  void companionNames() {
    assertThat(BackupNames.manifestNameOf("bouquet-20261226-020506.dump"))
        .isEqualTo("bouquet-20261226-020506.dump.json");
    assertThat(BackupNames.partialNameOf("bouquet-20261226-020506.dump"))
        .isEqualTo("bouquet-20261226-020506.dump.partial");
    assertThat(BackupNames.isPartial("bouquet-20261226-020506.dump.partial")).isTrue();
    assertThat(BackupNames.isPartial("x.tmp")).isTrue();
    assertThat(BackupNames.isPartial("bouquet-20261226-020506.dump")).isFalse();
  }

  @Test
  @DisplayName("manual- で始まる古い写しは、仕組みが触らない")
  void legacyManualCopies() {
    assertThat(BackupNames.isLegacyManual("manual-20261201.dump")).isTrue();
    assertThat(BackupNames.isLegacyManual("bouquet-20261226-020506.dump")).isFalse();
    assertThat(BackupNames.isLegacyManual(null)).isFalse();
  }
}
