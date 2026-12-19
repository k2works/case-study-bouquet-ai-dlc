package com.bouquet.web;

import com.bouquet.accounts.screen.AccountsScreen;
import com.bouquet.accounts.screen.OperatorView;
import com.bouquet.accounts.screen.SessionExpiry;
import com.bouquet.accounts.screen.SessionScreen;
import com.bouquet.shared.Result;
import com.bouquet.shared.SessionToken;
import org.springframework.stereotype.Component;

/** ログインしている人が開いた画面です。操作者と、延ばした後の期限を持ちます。 */
public record OpenedScreen(OperatorView operator, SessionExpiry expiry) {

  /** 画面を開いたことを伝えて期限を延ばし、操作者を読みます（BR10.2）。どのログインしている画面も、ここを通ります。 */
  @Component
  public static class Opener {

    private final SessionScreen sessions;
    private final AccountsScreen accounts;

    Opener(SessionScreen sessions, AccountsScreen accounts) {
      this.sessions = sessions;
      this.accounts = accounts;
    }

    public Result<OpenedScreen> open(SessionToken token) {
      return sessions
          .screenOpened(token)
          .then(expiry ->
              accounts.currentOperator(token).map(operator -> new OpenedScreen(operator, expiry)));
    }
  }
}
