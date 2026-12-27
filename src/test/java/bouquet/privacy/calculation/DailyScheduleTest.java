package bouquet.privacy.calculation;

import static org.assertj.core.api.Assertions.assertThat;

import bouquet.privacy.calculation.DailySchedule.Decision;
import java.time.Instant;
import java.time.LocalTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("u8")
@DisplayName("1 日 1 回の処理を行うかの判定。日本時間の 2:00（BR50.1）")
class DailyScheduleTest {
  // 日本時間 2026-12-26 の各時刻（UTC は 9 時間前）。
  private static final Instant JST_0130 = Instant.parse("2026-12-25T16:30:00Z");
  private static final Instant JST_0159 = Instant.parse("2026-12-25T16:59:59Z");
  private static final Instant JST_0200 = Instant.parse("2026-12-25T17:00:00Z");
  private static final Instant JST_1000 = Instant.parse("2026-12-26T01:00:00Z");
  private static final Instant JST_YESTERDAY_0300 = Instant.parse("2026-12-24T18:00:00Z");
  private static final Instant JST_TODAY_0200_STARTED = Instant.parse("2026-12-25T17:00:05Z");

  @Test
  @DisplayName("時刻は定数 1 か所で、日本時間の 2:00")
  void runAtIsOneConstant() {
    assertThat(DailySchedule.RUN_AT).isEqualTo(LocalTime.of(2, 0));
  }

  @Test
  @DisplayName("2:00 の前は行わず、2:00 ちょうどから行う")
  void aroundTheRunTime() {
    assertThat(DailySchedule.decide(JST_0159, JST_YESTERDAY_0300, false))
        .isEqualTo(Decision.SKIP_TOO_EARLY);
    assertThat(DailySchedule.decide(JST_0130, JST_YESTERDAY_0300, false))
        .isEqualTo(Decision.SKIP_TOO_EARLY);
    assertThat(DailySchedule.decide(JST_0200, JST_YESTERDAY_0300, false)).isEqualTo(Decision.RUN);
    assertThat(DailySchedule.shouldRun(JST_0200, JST_YESTERDAY_0300, false)).isTrue();
  }

  @Test
  @DisplayName("動かなかった日の追い付き。今日まだ一度も始めていなければ、起動のときに行う")
  void catchesUpWhenNotStartedToday() {
    assertThat(DailySchedule.decide(JST_1000, JST_YESTERDAY_0300, false)).isEqualTo(Decision.RUN);
    assertThat(DailySchedule.decide(JST_1000, null, false)).isEqualTo(Decision.RUN);
  }

  @Test
  @DisplayName("今日すでに始めていれば、失敗した日でも自動のやり直しをしない")
  void doesNotRetryTheSameDay() {
    assertThat(DailySchedule.decide(JST_1000, JST_TODAY_0200_STARTED, false))
        .isEqualTo(Decision.SKIP_ALREADY_STARTED);
    assertThat(DailySchedule.shouldRun(JST_1000, JST_TODAY_0200_STARTED, false)).isFalse();
  }

  @Test
  @DisplayName("休止の間は行わない。休止が終われば追い付く")
  void suspendedSkipsAndCatchesUpLater() {
    assertThat(DailySchedule.decide(JST_1000, JST_YESTERDAY_0300, true))
        .isEqualTo(Decision.SKIP_SUSPENDED);
    assertThat(DailySchedule.decide(JST_1000, JST_YESTERDAY_0300, false)).isEqualTo(Decision.RUN);
  }

  @Test
  @DisplayName("日付は日本時間で決める。UTC では同じ日でも、日本時間では翌日なら追い付く")
  void dayIsInJapanTime() {
    // 最後の始まりは UTC の 12-25 20:00（日本時間の 12-26 5:00）。今は日本時間の 12-26 10:00。
    var startedJstToday = Instant.parse("2026-12-25T20:00:00Z");

    assertThat(DailySchedule.decide(JST_1000, startedJstToday, false))
        .isEqualTo(Decision.SKIP_ALREADY_STARTED);
    // 日本時間の翌日 0:30 は、2:00 前なので行わない。処理の途中で 0 時をまたいでも、次の判定は新しい日。
    var nextMidnight = Instant.parse("2026-12-26T15:30:00Z");
    assertThat(DailySchedule.decide(nextMidnight, startedJstToday, false))
        .isEqualTo(Decision.SKIP_TOO_EARLY);
    assertThat(DailySchedule.decide(Instant.parse("2026-12-26T17:00:00Z"), startedJstToday, false))
        .isEqualTo(Decision.RUN);
  }
}
