package com.example.bouquet.staffaccess.domain;

/**
 * 登録したスタッフ。
 *
 * @param loginName ログイン名。大文字と小文字を区別する
 * @param displayName 画面に示す名前
 * @param passwordHash 元に戻せない形にしたパスワード
 * @param active 利用できるか
 */
public record StaffAccount(
    String loginName, String displayName, String passwordHash, boolean active) {

  /** 記録や画面に、元に戻せない形の値も出さない。 */
  @Override
  public String toString() {
    return "StaffAccount[active=" + active + "]";
  }
}
