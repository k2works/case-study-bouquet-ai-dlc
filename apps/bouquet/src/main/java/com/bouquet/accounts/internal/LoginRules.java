package com.bouquet.accounts.internal;

import java.time.Duration;

/** ログインの停止と期限の値です。どの値も、ここだけに置きます（BR9.1、BR10.1、BR10.7、NFR11.7）。 */
final class LoginRules {

  /** 続けて失敗すると、ログインを止める回数。 */
  static final int FAILURES_TO_LOCK = 5;

  /** ログインを止めておく時間。 */
  static final Duration LOCK = Duration.ofMinutes(15);

  /** 最後の失敗からこの時間がたつと、失敗を 1 回目から数え直し、記録も消せる。 */
  static final Duration FAILURE_KEPT = Duration.ofHours(24);

  /** 最後の操作からこの時間がたつと、ログインが切れる。 */
  static final Duration SESSION_LIFETIME = Duration.ofHours(2);

  /** 期限のこの時間前から、もうすぐ切れることを知らせる。 */
  static final Duration EXPIRY_WARNING = Duration.ofMinutes(5);

  /** 最後の操作からこの時間がたったログインの状態は、消せる。期限の 24 時間後に当たる。 */
  static final Duration SESSION_KEPT = SESSION_LIFETIME.plusHours(24);

  /** 最後の操作の日時は、前の記録からこの時間がたつまで書き直さない。 */
  static final Duration ACTIVITY_STEP = Duration.ofSeconds(1);

  /** 1 回の掃除で、それぞれの表から消す数の上限。 */
  static final int CLEANUP_LIMIT = 100;

  private LoginRules() {}
}
