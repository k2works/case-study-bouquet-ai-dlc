package bouquet.privacy.calculation;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

/** 控えを消す日（BR49.2）。ファイルを知らない。 */
public final class BackupRetention {
  /** 控えを残す日数。作った日から数える。 */
  public static final int KEEP_DAYS = 30;

  /** 控えの種類。残す日数は、どれも同じ。 */
  public static final List<String> KINDS = List.of("daily", "upgrade", "manual", "before-restore");

  private static final ZoneId JAPAN = ZoneId.of("Asia/Tokyo");

  private BackupRetention() {}

  /** 作った日に 30 日を足した日以降なら、消す。 */
  public static boolean isDue(LocalDate createdOn, LocalDate today) {
    return !today.isBefore(createdOn.plusDays(KEEP_DAYS));
  }

  /** 作った日。一覧の日付、なければ名前の日付、それもなければ更新日時（日本時間）。 */
  public static LocalDate createdOn(
      Optional<LocalDate> manifestDate, String name, Instant lastModified) {
    return manifestDate
        .or(() -> BackupNames.dateOf(name))
        .orElseGet(() -> LocalDate.ofInstant(lastModified, JAPAN));
  }

  /** 仕組みが消してよい名前か。決めた形の控えだけ。 */
  public static boolean isManaged(String fileName) {
    return BackupNames.isValid(fileName);
  }
}
