package com.bouquet.accounts.screen;

import com.bouquet.shared.Result;
import com.bouquet.shared.SessionToken;

/**
 * ログインの期限の、画面用の入口です（契約 C2）。ログインしている本人だけが使えます。
 *
 * <p>ログインの状態がない人と停止されたスタッフには NOT_LOGGED_IN、切れたログインには SESSION_EXPIRED を返し、期限は延ばしません。
 */
public interface SessionScreen {

  /** 期限を読みます。延ばしません。 */
  Result<SessionExpiry> readExpiry(SessionToken token);

  /** 期限を延ばします。本人がボタンで行ったときだけ使います（BR11.2）。 */
  Result<SessionExpiry> extend(SessionToken token);

  /** 業務の部品の入口を呼ばない画面を開いたことを伝え、期限を延ばします（BR10.2）。 */
  Result<SessionExpiry> screenOpened(SessionToken token);
}
