package com.bouquet.accounts.internal;

import com.bouquet.accounts.parts.Operator;
import java.time.Duration;
import java.time.OffsetDateTime;

/**
 * 読み出したログインの状態です。使えるかどうかは、ここの値だけで決めます（BR10.1、BR12.5）。
 *
 * @param operator 最新の氏名と役割を付けた操作者
 * @param active スタッフが停止されていれば false。得意先はいつも true
 * @param lastActivityAt 記録されている、最後の操作の日時
 */
record LoginState(Operator operator, boolean active, OffsetDateTime lastActivityAt) {

  /** 使った日時に進めた状態です。 */
  LoginState usedAt(OffsetDateTime now) {
    return new LoginState(operator, active, now);
  }

  /** 最後の操作から、ちょうど 2 時間たったときから切れます。 */
  boolean isExpired(OffsetDateTime now) {
    return Duration.between(lastActivityAt, now).compareTo(LoginRules.SESSION_LIFETIME) >= 0;
  }
}
