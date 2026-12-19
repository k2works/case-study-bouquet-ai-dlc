package bouquet.accounts;

import bouquet.shared.Secret;
import java.security.SecureRandom;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.stereotype.Component;

/** パスワードを元に戻せない形にすることと、仮のパスワードを作ること（NFR4.1、BR3.13）。 */
@Component
class Passwords {
  private static final int SALT_BYTES = 16;
  private static final int HASH_BYTES = 32;
  private static final int PARALLELISM = 1;

  /** 19 MiB。 */
  private static final int MEMORY_KIB = 19_456;

  /** 基準の PC で 1 回 100 から 300 ミリ秒になる数。下限は 2。測った値は docs/operations.md に書く。 */
  private static final int ITERATIONS = 7;

  private static final int TEMPORARY_LENGTH = 16;

  /** 見分けにくい 0 O o 1 l I i を除いた英数字。 */
  private static final String TEMPORARY_LETTERS =
      "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghjkmnpqrstuvwxyz23456789";

  private final Argon2PasswordEncoder encoder =
      new Argon2PasswordEncoder(SALT_BYTES, HASH_BYTES, PARALLELISM, MEMORY_KIB, ITERATIONS);
  private final SecureRandom random = new SecureRandom();

  /** 登録のない ID のときに確かめる、だれのものでもない値。かかる時間をそろえるため。 */
  private final String nobodyProof = encoder.encode(createTemporary().reveal());

  String prove(Secret password) {
    return encoder.encode(password.reveal());
  }

  boolean matches(Secret password, String proof) {
    return encoder.matches(password.reveal(), proof);
  }

  /** 担当者がいるときと同じ手間をかけて、必ず「違う」とする。 */
  void matchNobody(Secret password) {
    encoder.matches(password.reveal(), nobodyProof);
  }

  boolean needsUpgrade(String proof) {
    return encoder.upgradeEncoding(proof);
  }

  Secret createTemporary() {
    var result = new StringBuilder(TEMPORARY_LENGTH);
    for (var i = 0; i < TEMPORARY_LENGTH; i++) {
      result.append(TEMPORARY_LETTERS.charAt(random.nextInt(TEMPORARY_LETTERS.length())));
    }
    return new Secret(result.toString());
  }
}
