package com.example.bouquet.storefrontui;

import com.example.bouquet.ordering.application.CancelOutcome;
import com.example.bouquet.ordering.application.Ordering;
import java.time.OffsetDateTime;

/** 部品の境目の試験だけが読み込む、違反の部品（Q9）。Ordering.cancelOrder を 1 回直接呼ぶ。動かさない。 */
final class CancelCallProbe {

  private CancelCallProbe() {}

  static CancelOutcome cancel(Ordering ordering, OffsetDateTime now) {
    return ordering.cancelOrder("A-0001", now);
  }
}
