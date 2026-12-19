package com.example.bouquet.staffaccess.domain;

import com.example.bouquet.shared.SecretText;

/** パスワードを元に戻せない形にし、照らし合わせる。 */
public interface PasswordHasher {

  /** 元に戻せない形にする。同じパスワードでも、毎回違う値になる。 */
  String hash(SecretText password);

  /** 元に戻せない形の値と合うかを調べる。 */
  boolean matches(SecretText password, String passwordHash);
}
