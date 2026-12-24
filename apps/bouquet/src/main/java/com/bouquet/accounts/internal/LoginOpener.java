package com.bouquet.accounts.internal;

import com.bouquet.accounts.parts.Operator;
import com.bouquet.accounts.screen.LoginTicket;
import com.bouquet.accounts.screen.OperatorView;
import com.bouquet.shared.JapanClock;
import com.bouquet.shared.RefusalReason;
import com.bouquet.shared.Result;
import com.bouquet.shared.SessionToken;
import org.springframework.stereotype.Component;

/** ログインした状態を作ります。ログインと会員登録が使います。 */
@Component
class LoginOpener {

  private final LoginFailures failures;
  private final LoginSessionStore sessions;
  private final AccountLocks locks;
  private final JapanClock clock;

  LoginOpener(
      LoginFailures failures, LoginSessionStore sessions, AccountLocks locks, JapanClock clock) {
    this.failures = failures;
    this.sessions = sessions;
    this.locks = locks;
    this.clock = clock;
  }

  /**
   * パスワードを確かめた後の状態のままのときだけ、ログインの状態を作ります（NFR4.16）。
   *
   * <p>アカウントの行を共有ロックで読み直し、いない、停止された、保存用の値が確かめたときと違う（再設定か消去が先に保存された）のどれかなら、何も作らず断ります。
   *
   * @param passwordHash パスワードを確かめたときの、保存用の値
   */
  Result<LoginTicket> openIfUnchanged(
      SessionToken previous, Operator operator, String email, String passwordHash) {
    boolean unchanged =
        locks
            .readShared(operator.kind(), operator.id())
            .filter(AccountLocks.Locked::active)
            .filter(locked -> locked.passwordHash().equals(passwordHash))
            .isPresent();
    return unchanged
        ? Result.ok(open(previous, operator, email))
        : Result.refused(RefusalReason.CREDENTIALS_MISMATCH);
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
