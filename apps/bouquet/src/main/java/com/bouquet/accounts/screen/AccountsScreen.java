package com.bouquet.accounts.screen;

import com.bouquet.shared.Result;
import com.bouquet.shared.SessionToken;

/**
 * アカウントの画面用の入口です。
 *
 * <p>会員登録とログインは誰でも使えます。受け取る番号は、同じブラウザーの前のログインを消すためだけに使います（BR2.5）。
 */
public interface AccountsScreen {

  /** 得意先のアカウントを作り、続けてログインした状態にします（BR2.1）。 */
  Result<LoginTicket> registerCustomer(SessionToken current, CustomerRegistration registration);

  /** 得意先だけから探して、ログインさせます（BR2.4）。 */
  Result<LoginTicket> loginCustomer(SessionToken current, Credentials credentials);

  /** スタッフだけから探して、ログインさせます（BR2.4）。 */
  Result<LoginTicket> loginStaff(SessionToken current, Credentials credentials);

  /** 画面に出す操作者を読みます（契約 C1）。ログインしている本人だけが使えます。 */
  Result<OperatorView> currentOperator(SessionToken token);
}
