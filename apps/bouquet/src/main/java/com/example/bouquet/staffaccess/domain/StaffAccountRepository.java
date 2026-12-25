package com.example.bouquet.staffaccess.domain;

import java.util.Optional;

/** スタッフの保存先。 */
public interface StaffAccountRepository {

  /** ログイン名でスタッフを探す。 */
  Optional<StaffAccount> find(String loginName);

  /** スタッフを足す。同じログイン名があれば、何も変えずに例外にする。 */
  void add(StaffAccount account);

  /** パスワードを変換した値を置き換える。書き換えた行の数を返す。 */
  int updatePassword(String loginName, String passwordHash);

  /** 利用できないようにする。書き換えた行の数を返す。 */
  int deactivate(String loginName);
}
