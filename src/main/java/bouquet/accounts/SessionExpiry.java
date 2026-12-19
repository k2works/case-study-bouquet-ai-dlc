package bouquet.accounts;

/** ログインが期限で終わった理由。session-expired の details に入れる。 */
public enum SessionExpiry {
  /** 8 時間操作がなかった。 */
  IDLE,
  /** 仮のパスワードのまま 24 時間たった。 */
  TEMPORARY_PASSWORD
}
