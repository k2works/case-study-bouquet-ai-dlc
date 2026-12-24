package com.bouquet.accounts.internal;

import java.util.UUID;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** パスワードを、元に戻せない値にして保存し、照合します（NFR4.1）。 */
@Component
class PasswordHasher {

  private static final String ARGON2ID_PREFIX = "$argon2id$";

  private final PasswordEncoder encoder;

  /** 誰のものでもない値。アカウントがないときの照合に使います。 */
  private final String nobodysHash;

  PasswordHasher() {
    this(argon2id());
  }

  PasswordHasher(PasswordEncoder encoder) {
    this.encoder = encoder;
    this.nobodysHash = encoder.encode(UUID.randomUUID().toString());
  }

  /** 混ぜる値 16 バイト、結果 32 バイト、並列 1、メモリー 19 MiB、繰り返し 2 回の Argon2id です。 */
  static PasswordEncoder argon2id() {
    return new Argon2PasswordEncoder(16, 32, 1, 19_456, 2);
  }

  String hash(String password) {
    return encoder.encode(password);
  }

  /** Argon2id の形でない保存用の値（消した会員の値）は、例外にせず、一致しないとして扱います（NFR4.17）。 */
  boolean matches(String password, String passwordHash) {
    if (!passwordHash.startsWith(ARGON2ID_PREFIX)) {
      return matchesNobody(password);
    }
    return encoder.matches(password, passwordHash);
  }

  /** アカウントがないときに使います。かかる時間から有無が分からないように、照合と同じ計算をします（NFR4.3）。 */
  boolean matchesNobody(String password) {
    encoder.matches(password, nobodysHash);
    return false;
  }
}
