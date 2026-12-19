package com.bouquet.accounts.parts;

import com.bouquet.shared.Result;
import com.bouquet.shared.SessionToken;

/** 操作者を確かめます（契約 C1、BR5.1）。業務の部品は、画面用の入口が呼ばれるたびに、最初にこれを呼びます。 */
@FunctionalInterface
public interface OperatorCheck {

  /**
   * ログインの番号から操作者を求め、使える人かを確かめます。
   *
   * @param requirement 使える人。書かれていなければ（null）、誰が呼んでも断る
   * @return 操作者。断る理由は NOT_LOGGED_IN、STAFF_ONLY、CUSTOMER_ONLY、ROLE_MISSING のどれか
   */
  Result<Operator> check(SessionToken token, Requirement requirement);
}
