package com.bouquet.accounts.parts;

import com.bouquet.shared.Result;

/** 注文する本人の連絡先を読みます（契約 C1）。 */
@FunctionalInterface
public interface CustomerContacts {

  /**
   * 確かめた操作者の連絡先を読みます。
   *
   * @return 連絡先。得意先でないか、いなければ NOT_FOUND
   */
  Result<CustomerContact> contactOf(Operator operator);
}
