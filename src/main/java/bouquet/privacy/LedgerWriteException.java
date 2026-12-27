package bouquet.privacy;

/** 求めの記録に書けなかった。書いていないものとして扱う（書きかけは、可能なら元の長さに戻してある）。 */
class LedgerWriteException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  LedgerWriteException(String message, Throwable cause) {
    super(message, cause);
  }
}
