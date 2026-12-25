package com.example.bouquet.storefrontui;

import com.example.bouquet.ordering.application.CancelOutcome;
import com.example.bouquet.ordering.application.Ordering;
import java.time.OffsetDateTime;
import java.util.function.BiFunction;

/** 部品の境目の試験だけが読み込む、違反の部品（Q9）。Ordering.cancelOrder をメソッド参照で持つ。動かさない。 */
final class CancelReferenceProbe {

  private CancelReferenceProbe() {}

  static BiFunction<String, OffsetDateTime, CancelOutcome> cancel(Ordering ordering) {
    return ordering::cancelOrder;
  }
}
