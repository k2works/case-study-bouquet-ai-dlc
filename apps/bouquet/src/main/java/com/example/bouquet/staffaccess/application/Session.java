package com.example.bouquet.staffaccess.application;

import java.time.OffsetDateTime;

/**
 * ログイン中のスタッフ（CT9）。
 *
 * @param sessionId ログイン中の印
 * @param displayName 画面に示す名前
 * @param loginName ログイン名。同じスタッフの、ほかのログイン中の状態を見分けるために使う（U3 の SC9）
 * @param expiresAt 使えなくなる時刻。最後に操作した日時 + 30 分（BR34.1）
 */
public record Session(
    String sessionId, String displayName, String loginName, OffsetDateTime expiresAt) {

  /** 記録や画面に、印とログイン名を出さない。 */
  @Override
  public String toString() {
    return "Session[非表示]";
  }
}
