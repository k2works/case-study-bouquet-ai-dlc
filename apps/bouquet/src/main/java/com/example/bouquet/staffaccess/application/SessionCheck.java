package com.example.bouquet.staffaccess.application;

/** ログイン中かの答え（CT9）。Active のほかは、すべて断る。 */
public sealed interface SessionCheck {

  /** ログイン中。 */
  record Active(Session session) implements SessionCheck {}

  /** 最後の操作から 30 分たち、使えなくなった（BR34.1）。ログイン中の状態は消した。 */
  record Expired() implements SessionCheck {}

  /** ログインしていない。 */
  record NotLoggedIn() implements SessionCheck {}
}
