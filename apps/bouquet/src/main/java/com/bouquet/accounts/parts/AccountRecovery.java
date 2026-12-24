package com.bouquet.accounts.parts;

import com.bouquet.shared.OperatorKind;
import com.bouquet.shared.Result;

/** パスワードの再設定と、得意先の本人の照合を、手順書の道具から行います（BR32.1、BR32.2）。画面からは使えません（BR30.1）。 */
public interface AccountRecovery {

  /**
   * パスワードを置き換え、ログインの状態をすべて切り、失敗の回数と停止を戻します。停止したスタッフにも再設定できます。
   *
   * <p>配列は、保存用の値を作ったらすぐ、0 で埋めます。
   *
   * @return アカウントの番号。いなければ（消した会員を含む）NOT_FOUND、決まりに合わなければ INVALID_INPUT
   */
  Result<Long> resetPassword(OperatorKind kind, String email, char[] newPassword);

  /**
   * 登録済みの氏名と電話番号と比べ、一致したかどうかだけを返します。何も変えません。
   *
   * <p>登録がない、消した会員、氏名か電話番号が違う、のどれも、同じ false を返します。
   *
   * @return 一致したか。氏名か電話番号が空なら INVALID_INPUT
   */
  Result<Boolean> verifyCustomer(String email, String name, String phone);
}
