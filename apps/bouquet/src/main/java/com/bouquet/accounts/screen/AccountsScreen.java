package com.bouquet.accounts.screen;

import com.bouquet.shared.Result;
import com.bouquet.shared.SessionToken;

/**
 * アカウントの画面用の入口です。
 *
 * <p>会員登録、ログイン、ログアウトは誰でも使えます。受け取る番号は、同じブラウザーのログインを消すためだけに使います（BR2.5、BR11.1）。
 */
public interface AccountsScreen {

  /** 得意先のアカウントを作り、続けてログインした状態にします（BR2.1、BR8.1、BR8.2）。 */
  Result<LoginTicket> registerCustomer(SessionToken current, CustomerRegistration registration);

  /** 得意先だけから探して、ログインさせます。続けて失敗すると止めます（BR2.4、BR9.1）。 */
  Result<LoginTicket> loginCustomer(SessionToken current, Credentials credentials);

  /** スタッフだけから探して、ログインさせます。続けて失敗すると止めます（BR2.4、BR9.1）。 */
  Result<LoginTicket> loginStaff(SessionToken current, Credentials credentials);

  /** 画面に出す操作者を読みます（契約 C1）。ログインしている本人だけが使えます。期限は延ばしません。 */
  Result<OperatorView> currentOperator(SessionToken token);

  /** このブラウザーのログインだけを消します。切れていても、消えていても、成功にします（BR11.1）。 */
  Result<Void> logout(SessionToken token);
}
