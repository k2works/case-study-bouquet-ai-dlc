package com.bouquet.shared;

import java.time.InstantSource;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import org.springframework.stereotype.Component;

/**
 * 日本時間の時計です。今の日時は、ここだけから求めます（NFR9.1）。
 *
 * <p>1 つの操作の中で同じ「今日」を使うように、操作の初めに {@link #now()} を 1 回だけ呼び、日付はその値から求めます（BR1.3）。
 */
@Component
public class JapanClock {

  private static final ZoneId JAPAN = ZoneId.of("Asia/Tokyo");

  private final InstantSource source;

  public JapanClock() {
    this(InstantSource.system());
  }

  /** テストで、好きな日時に替えるために使います。 */
  public JapanClock(InstantSource source) {
    this.source = source;
  }

  /** 保存した日時を、日本時間の日付にします。 */
  public static LocalDate dateOf(OffsetDateTime moment) {
    return moment.atZoneSameInstant(JAPAN).toLocalDate();
  }

  /** 今の日時です。保存できる細かさ（マイクロ秒）にそろえます。 */
  public OffsetDateTime now() {
    return source.instant().atZone(JAPAN).toOffsetDateTime().truncatedTo(ChronoUnit.MICROS);
  }
}
