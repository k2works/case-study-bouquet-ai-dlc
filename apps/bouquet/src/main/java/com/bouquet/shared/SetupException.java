package com.bouquet.shared;

/** 設定が足りないか誤っているので、動かさずに止めることを表します。文章には、設定の名前だけを入れ、値は入れません。 */
public class SetupException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public SetupException(String message) {
    super(message);
  }
}
