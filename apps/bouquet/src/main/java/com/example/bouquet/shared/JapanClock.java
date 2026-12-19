package com.example.bouquet.shared;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

/** 日本時間の時計。PC の時刻の地域の設定は使わない（RD7）。 */
public final class JapanClock {

  private static final ZoneId JAPAN = ZoneId.of("Asia/Tokyo");

  private final Clock clock;

  /** もとにする時計を受け取る。 */
  public JapanClock(Clock clock) {
    this.clock = clock.withZone(JAPAN);
  }

  /** 今の日時。秒まで。 */
  public OffsetDateTime now() {
    return OffsetDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS);
  }
}
