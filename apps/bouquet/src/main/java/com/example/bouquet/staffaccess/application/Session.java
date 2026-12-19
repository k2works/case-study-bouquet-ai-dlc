package com.example.bouquet.staffaccess.application;

/**
 * ログイン中のスタッフ（CT9）。
 *
 * @param sessionId ログイン中の印
 * @param displayName 画面に示す名前
 */
public record Session(String sessionId, String displayName) {

  /** 記録や画面に、印を出さない。 */
  @Override
  public String toString() {
    return "Session[非表示]";
  }
}
