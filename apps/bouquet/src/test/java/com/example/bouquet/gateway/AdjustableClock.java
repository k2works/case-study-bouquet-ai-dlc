package com.example.bouquet.gateway;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 試験のコードにだけある、進められる時計（RD53、TSD-14）。PC の時刻と同じように流れ、{@link #advance} で進めた分だけ先になる。 ブラウザーの時計（{@code
 * page.clock()}）も同じ時刻から流れるので、同じだけ進めれば、両方の時刻がそろう。本番の jar には入らない。
 */
final class AdjustableClock extends Clock {

  private final AtomicReference<Duration> ahead;
  private final ZoneId zone;

  AdjustableClock() {
    this(new AtomicReference<>(Duration.ZERO), ZoneOffset.UTC);
  }

  private AdjustableClock(AtomicReference<Duration> ahead, ZoneId zone) {
    this.ahead = ahead;
    this.zone = zone;
  }

  /** 時計を進める。同じもとから作った時計（地域を変えたもの）も、一緒に進む。 */
  void advance(Duration duration) {
    ahead.updateAndGet(current -> current.plus(duration));
  }

  @Override
  public Instant instant() {
    return Instant.now().plus(ahead.get());
  }

  @Override
  public ZoneId getZone() {
    return zone;
  }

  @Override
  public Clock withZone(ZoneId newZone) {
    return new AdjustableClock(ahead, newZone);
  }
}
