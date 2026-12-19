package com.example.bouquet.staffaccess.domain;

import java.util.Optional;

/** スタッフの保存先。 */
public interface StaffAccountRepository {

  /** ログイン名でスタッフを探す。 */
  Optional<StaffAccount> find(String loginName);

  /** スタッフを足す。同じログイン名があれば、何も変えずに例外にする。 */
  void add(StaffAccount account);
}
