package bouquet.privacy.calculation;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import org.jspecify.annotations.Nullable;

/** 終えた求めの記録を消してよい条件（BR47.4）。ファイルを知らない。 */
public final class LedgerRetention {
  /** 終えた日から、記録を残す日数。 */
  public static final int KEEP_DAYS = 31;

  private static final ZoneId JAPAN = ZoneId.of("Asia/Tokyo");

  private LedgerRetention() {}

  /** 求めの記録を消してよいか。終わりの状態で、終えた日（日本時間）に 31 日を足した日以降で、 置き場所が読め、終えた時刻より前に作った控えが残っていないときだけ。 */
  public static boolean mayDelete(
      ErasureProgress progress,
      @Nullable Instant finishedAt,
      LocalDate today,
      KeptBackups backups) {
    if (!progress.isFinished() || finishedAt == null || !backups.readable()) {
      return false;
    }
    var finishedOn = LocalDate.ofInstant(finishedAt, JAPAN);
    if (today.isBefore(finishedOn.plusDays(KEEP_DAYS))) {
      return false;
    }
    return backups.createdAt().stream().noneMatch(created -> created.isBefore(finishedAt));
  }
}
