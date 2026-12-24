package com.bouquet.accounts.internal;

/** 会員の個人情報を消した後に入れる値です（entities.md の erasedValues、BR33.2）。 */
final class ErasedValues {

  /** 氏名と電話番号に入れる文言です。 */
  static final String TEXT = "消去済み";

  /** Argon2id の形ではない固定の値です。どのパスワードとも合いません（NFR4.17）。 */
  static final String PASSWORD_HASH = "erased";

  private ErasedValues() {}

  /** 会員ごとに重ならない、元にたどれないメールアドレスです。 */
  static String emailOf(long customerId) {
    return "erased-" + customerId + EmailAddress.ERASED_SUFFIX;
  }
}
