package bouquet.shared;

import java.security.SecureRandom;
import java.time.Clock;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * 作った順に並ぶ番号（UUID の版 7）。
 *
 * <p>初めの 48 ビットに時刻（ミリ秒）、次の 12 ビットに同じ時刻の中での順番、残りに無作為の値を置く。
 */
@Component
public class TimeOrderedIds {
  private static final int MAX_SEQUENCE = 0xFFF;

  private final Clock clock;
  private final SecureRandom random = new SecureRandom();
  private long lastMillis;
  private int sequence;

  public TimeOrderedIds(Clock clock) {
    this.clock = clock;
  }

  public String next() {
    var high = nextHigh();
    var low = (random.nextLong() & 0x3FFF_FFFF_FFFF_FFFFL) | 0x8000_0000_0000_0000L;
    return new UUID(high, low).toString();
  }

  private synchronized long nextHigh() {
    var now = clock.millis();
    if (now > lastMillis) {
      lastMillis = now;
      sequence = 0;
    } else if (sequence < MAX_SEQUENCE) {
      sequence++;
    } else {
      // 同じ時刻の順番を使い切ったら、時刻を 1 ミリ秒進めて並びを保つ。
      lastMillis++;
      sequence = 0;
    }
    return (lastMillis << 16) | 0x7000L | sequence;
  }
}
