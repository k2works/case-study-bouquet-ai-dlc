package bouquet.privacy;

import java.time.Duration;

/** 順番待ちと門の待ちを合わせた、1 つの待ちの予算（NFR7.43。既定は 5 秒）。 */
final class WaitBudget {
  static final Duration DEFAULT = Duration.ofSeconds(5);

  private final long deadlineNanos;

  WaitBudget(Duration total) {
    this.deadlineNanos = System.nanoTime() + total.toNanos();
  }

  /** 残り。尽きていれば 0。 */
  Duration remaining() {
    return Duration.ofNanos(Math.max(0, deadlineNanos - System.nanoTime()));
  }
}
