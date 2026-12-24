package com.bouquet.accounts.parts;

import java.util.List;
import java.util.Optional;

/**
 * 会員の個人情報を消す、アカウント側の部品です（BR33.2）。
 *
 * <p>取引は、受注の側（ordering の入口）が張ります。{@link #lock} と {@link #erase} は、その取引の中でだけ動きます。
 */
public interface CustomerErasing {

  /**
   * メールアドレス（前後の空白を除き、小文字にそろえて探す）の会員の行を、更新用にロックします。
   *
   * @return 会員の番号。いなければ空
   */
  Optional<Long> lock(String email);

  /** 会員の個人情報を消した後の値に置き換え、ログインの状態とログインの失敗の記録を消します。行は残します。 */
  void erase(long customerId);

  /**
   * 消した後も残っている、会員の場所と項目の名前を返します（BR35.1）。値は返しません。
   *
   * @return 残りがなければ空。会員がいなければ、その旨の 1 件
   */
  List<String> remaining(long customerId);
}
