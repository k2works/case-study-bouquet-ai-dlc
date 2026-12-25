package com.example.bouquet.shared;

import java.util.function.LongSupplier;

/**
 * かかった時間を測る、単調な時刻（OD10、Q3）。日時の時計とは別で、日付と時刻の計算には使わない。WEB の確定と電話の受け付けの両方が使う（RD64）。
 * もとにする時刻は、時計を読んでよい部品（bootstrap）が渡す。試験では、読むたびに決まった時間だけ進む部品に替える。
 */
public class MonotonicClock {

  private final LongSupplier source;

  /** もとにする、ナノ秒の単調な時刻を受け取る。 */
  public MonotonicClock(LongSupplier source) {
    this.source = source;
  }

  /** ナノ秒の、単調に増える値。差だけに意味がある。 */
  public long nanos() {
    return source.getAsLong();
  }
}
