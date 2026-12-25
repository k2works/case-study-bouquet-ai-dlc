package com.example.bouquet.staffaccess.application;

import java.time.Duration;

/** 延ばさない確かめの答え（CT9、BR34.8）。最後に操作した日時を変えない。 */
public sealed interface ExpiryCheck {

  /**
   * ログイン中。
   *
   * @param remaining 使えなくなるまでの長さ
   */
  record Active(Duration remaining) implements ExpiryCheck {}

  /** 30 分の時間切れか利用の停止で、ログイン中の状態を終わらせた。どちらかは示さない。 */
  record Ended() implements ExpiryCheck {}

  /** 印がないか、知らない印。 */
  record NotLoggedIn() implements ExpiryCheck {}
}
