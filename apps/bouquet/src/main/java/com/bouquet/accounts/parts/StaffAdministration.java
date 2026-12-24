package com.bouquet.accounts.parts;

import com.bouquet.shared.Result;

/** スタッフのアカウントを、手順書の道具から追加し、停止します（BR31.1〜BR31.3）。画面からは使えません（BR30.1）。 */
public interface StaffAdministration {

  /**
   * 有効なスタッフを追加します。誤りは、すべて返します。
   *
   * @return スタッフの番号。誤りは INVALID_INPUT（重なりは email に DUPLICATE）
   */
  Result<Long> add(NewStaff staff);

  /**
   * スタッフを停止し、ログインの状態をすべて切ります。すでに停止していれば、何も変えずに成功します。
   *
   * @param email 前後の空白を除き、小文字にそろえて探す
   * @return スタッフの番号。いなければ NOT_FOUND、有効なスタッフの最後の 1 人なら LAST_ACTIVE_STAFF
   */
  Result<Long> deactivate(String email);
}
