package com.bouquet.accounts.internal;

import com.bouquet.accounts.parts.Operator;
import com.bouquet.accounts.screen.LoginTicket;
import com.bouquet.accounts.screen.OperatorView;
import com.bouquet.shared.JapanClock;
import com.bouquet.shared.SessionToken;
import org.springframework.stereotype.Component;

/** ログインした状態を作ります。ログインと会員登録が使います。 */
@Component
class LoginOpener {

  private final LoginFailures failures;
  private final LoginSessionStore sessions;
  private final JapanClock clock;

  LoginOpener(LoginFailures failures, LoginSessionStore sessions, JapanClock clock) {
    this.failures = failures;
    this.sessions = sessions;
    this.clock = clock;
  }

  /**
   * 失敗の記録と前のログインを消し、新しい番号のログインに替えます（BR2.5、BR9.3）。
   *
   * <p>呼ぶ側の 1 つの保存のまとまりの中で使います。互いを待って止まらないように、いつも、失敗の記録、ログインの状態の順に触ります。
   */
  LoginTicket open(SessionToken previous, Operator operator, String email) {
    failures.forget(operator.kind(), email);
    if (previous.isPresent()) {
      sessions.remove(SessionTokens.idOf(previous));
    }
    SessionToken token = SessionTokens.issue();
    sessions.add(
        new LoginSession(SessionTokens.idOf(token), operator.kind(), operator.id(), clock.now()));
    return new LoginTicket(token, viewOf(operator));
  }

  static OperatorView viewOf(Operator operator) {
    return new OperatorView(operator.kind(), operator.name(), operator.roles());
  }
}
