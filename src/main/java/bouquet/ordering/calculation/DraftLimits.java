package bouquet.ordering.calculation;

import java.time.Duration;
import java.time.Instant;

/** 下書きの保管の期限（BR32.1）。仮の値は、ここだけが持つ。保存を知らない。 */
public final class DraftLimits {
  /** 下書きを残す時間。 */
  public static final Duration LIFETIME = Duration.ofHours(24);

  private DraftLimits() {}

  /** 最後に書いてから 24 時間たった下書きは、無いものとして扱う。ちょうど 24 時間で切れる。 */
  public static boolean isExpired(Instant updatedAt, Instant now) {
    return !now.isBefore(updatedAt.plus(LIFETIME));
  }
}
