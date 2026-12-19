package com.example.bouquet.staffaccess.application;

/** ログイン中かの答え（CT9）。Active のほかは、すべて断る。 */
public sealed interface SessionCheck {

  /** ログイン中。 */
  record Active(Session session) implements SessionCheck {}

  /** ログインしていない。 */
  record NotLoggedIn() implements SessionCheck {}
}
