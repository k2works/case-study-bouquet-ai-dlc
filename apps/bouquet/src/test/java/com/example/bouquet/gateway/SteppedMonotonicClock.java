package com.example.bouquet.gateway;

import com.example.bouquet.shared.MonotonicClock;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/** 試験のときだけ替える単調な時刻（Q3）。STEP を決めると、読むたびにその時間だけ進む。決めていないときは本当の時刻を返す。 */
class SteppedMonotonicClock extends MonotonicClock {

  static final AtomicReference<Duration> STEP = new AtomicReference<>();

  private final AtomicLong nanos = new AtomicLong();

  SteppedMonotonicClock() {
    super(System::nanoTime);
  }

  @Override
  public long nanos() {
    Duration step = STEP.get();
    return step == null ? super.nanos() : nanos.addAndGet(step.toNanos());
  }
}
