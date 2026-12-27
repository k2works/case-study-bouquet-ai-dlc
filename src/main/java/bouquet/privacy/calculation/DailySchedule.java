package bouquet.privacy.calculation;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import org.jspecify.annotations.Nullable;

/** 1 日 1 回の処理を、いま行うかの判定（BR50.1）。時計と保存を知らない。日は日本時間で決める。 */
public final class DailySchedule {
  /** 行う時刻（日本時間）。ここ 1 か所だけが持つ。 */
  public static final LocalTime RUN_AT = LocalTime.of(2, 0);

  private static final ZoneId JAPAN = ZoneId.of("Asia/Tokyo");

  /** 判定の結果。 */
  public enum Decision {
    RUN,
    SKIP_SUSPENDED,
    SKIP_ALREADY_STARTED,
    SKIP_TOO_EARLY
  }

  private DailySchedule() {}

  /**
   * いま行うか。休止の間は行わない。今日すでに始めていれば、失敗していても行わない。 2:00 より前は行わない。動かなかった日は、起動のときに追い付く。
   *
   * @param lastStartedAt 最後に始めた時刻。一度もなければ null
   */
  public static Decision decide(Instant now, @Nullable Instant lastStartedAt, boolean suspended) {
    if (suspended) {
      return Decision.SKIP_SUSPENDED;
    }
    var today = LocalDate.ofInstant(now, JAPAN);
    if (lastStartedAt != null && LocalDate.ofInstant(lastStartedAt, JAPAN).equals(today)) {
      return Decision.SKIP_ALREADY_STARTED;
    }
    if (LocalTime.ofInstant(now, JAPAN).isBefore(RUN_AT)) {
      return Decision.SKIP_TOO_EARLY;
    }
    return Decision.RUN;
  }

  public static boolean shouldRun(Instant now, @Nullable Instant lastStartedAt, boolean suspended) {
    return decide(now, lastStartedAt, suspended) == Decision.RUN;
  }
}
