package com.example.bouquet.staffaccess.application;

/** ログインの答え（CT9）。 */
public sealed interface LoginResult {

  /** ログインした。 */
  record LoggedIn(Session session) implements LoginResult {}

  /** ログイン名かパスワードが違う。どちらかは分からない。 */
  record Rejected() implements LoginResult {}
}
