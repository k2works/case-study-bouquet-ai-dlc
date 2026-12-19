package com.bouquet.accounts.internal;

import com.bouquet.shared.OperatorKind;
import java.time.OffsetDateTime;
import java.util.OptionalInt;
import org.springframework.stereotype.Component;

/** ログインの失敗を、アカウントの種類とメールアドレスで数え、消します。アドレスは、変えた値だけを保存します。 */
@Component
class LoginFailures {

  private final EmailKeys emailKeys;
  private final LoginFailureStore store;

  LoginFailures(EmailKeys emailKeys, LoginFailureStore store) {
    this.emailKeys = emailKeys;
    this.store = store;
  }

  /** 1 回失敗したと数え、続けて何回目かを返します。停止中なら空です。 */
  OptionalInt count(OperatorKind kind, String email, OffsetDateTime now) {
    return store.count(kind, emailKeys.keyOf(email), now);
  }

  /** 記録を 1 件だけ消します。停止も解けます。ログインの成功、会員登録、停止を解く道具（U7）が使います（NFR7.2）。 */
  void forget(OperatorKind kind, String email) {
    store.remove(kind, emailKeys.keyOf(email));
  }
}
