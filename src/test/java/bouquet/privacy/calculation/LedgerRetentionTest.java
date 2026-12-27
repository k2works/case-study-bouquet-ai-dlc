package bouquet.privacy.calculation;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u8")
@DisplayName("求めの記録を消す条件（BR47.4）")
class LedgerRetentionTest {
  // 日本時間の 2026-11-25 10:00 に終えた求め。
  private static final Instant FINISHED = Instant.parse("2026-11-25T01:00:00Z");
  private static final KeptBackups NONE = new KeptBackups(true, List.of());

  private static boolean may(ErasureProgress progress, LocalDate today, KeptBackups backups) {
    return LedgerRetention.mayDelete(progress, FINISHED, today, backups);
  }

  @Test
  @DisplayName("終えた日に 31 日を足した日以降で、それより前の控えが残らないときだけ消す")
  void thirtyOneDays() {
    assertThat(may(ErasureProgress.COMPLETED, LocalDate.of(2026, 12, 25), NONE)).isFalse();
    assertThat(may(ErasureProgress.COMPLETED, LocalDate.of(2026, 12, 26), NONE)).isTrue();
    assertThat(may(ErasureProgress.DECLINED, LocalDate.of(2026, 12, 26), NONE)).isTrue();
  }

  @Test
  @DisplayName("終えた時刻より前に作った控えが 1 つでも残っていれば消さない。後に作った控えは問わない")
  void keepsWhileOlderBackupsRemain() {
    var older = new KeptBackups(true, List.of(Instant.parse("2026-11-25T00:59:59Z")));
    var same = new KeptBackups(true, List.of(FINISHED));
    var newer = new KeptBackups(true, List.of(Instant.parse("2026-11-26T00:00:00Z")));
    var today = LocalDate.of(2027, 1, 20);

    assertThat(may(ErasureProgress.COMPLETED, today, older)).isFalse();
    assertThat(may(ErasureProgress.COMPLETED, today, same)).isTrue();
    assertThat(may(ErasureProgress.COMPLETED, today, newer)).isTrue();
  }

  @Test
  @DisplayName("控えの置き場所が読めないときは消さない")
  void unreadableBackupsKeepEverything() {
    assertThat(
            may(
                ErasureProgress.COMPLETED,
                LocalDate.of(2027, 6, 1),
                new KeptBackups(false, List.of())))
        .isFalse();
  }

  @Test
  @DisplayName("確かめ中と実行するの求めは、いつまでも消さない")
  void unfinishedRequestsAreNeverDeleted() {
    var farFuture = LocalDate.of(2030, 1, 1);

    assertThat(may(ErasureProgress.CHECKING, farFuture, NONE)).isFalse();
    assertThat(may(ErasureProgress.EXECUTING, farFuture, NONE)).isFalse();
  }

  @Test
  @DisplayName("終えた時刻がなければ、終わりの状態でも消さない")
  void needsFinishedAt() {
    assertThat(
            LedgerRetention.mayDelete(
                ErasureProgress.COMPLETED, null, LocalDate.of(2030, 1, 1), NONE))
        .isFalse();
  }

  @Test
  @DisplayName("日本時間の 0 時をまたぐ終えた時刻は、日本時間の日で数える")
  void countsInJapanTime() {
    // UTC では 11-25 の 15:00 は、日本時間では 11-26 の 0:00。
    var finished = Instant.parse("2026-11-25T15:00:00Z");

    assertThat(
            LedgerRetention.mayDelete(
                ErasureProgress.COMPLETED, finished, LocalDate.of(2026, 12, 26), NONE))
        .isFalse();
    assertThat(
            LedgerRetention.mayDelete(
                ErasureProgress.COMPLETED, finished, LocalDate.of(2026, 12, 27), NONE))
        .isTrue();
  }
}
