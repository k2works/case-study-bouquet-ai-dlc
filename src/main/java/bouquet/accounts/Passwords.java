package bouquet.accounts;

import bouquet.shared.Secret;
import bouquet.shared.database.ConcurrencyLimit;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.stereotype.Component;

/** パスワードを元に戻せない形にすることと、仮のパスワードを作ること（NFR4.1、BR3.13）。 */
@Component
class Passwords {
  private static final Logger LOG = LoggerFactory.getLogger(Passwords.class);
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

  /** 担当者の確かめの同時の数。確かめの間に接続を持つため、最大 2 本に抑える（U2 の 4 から下げた）。 */
  static final int STAFF_VERIFY = 2;

  /** 得意先の確かめの同時の数の初めの値。確かめの間、接続も門も持たない。測って合格すれば 8 に上げてよい（Step 56）。 */
  static final int CUSTOMER_VERIFY = 6;

  private static final Duration SLOT_WAIT = Duration.ofSeconds(5);

  private final ConcurrencyLimit staffLimit;
  private final ConcurrencyLimit customerLimit;

  /** 登録のない ID のときに確かめる、だれのものでもない値。かかる時間をそろえるため。 */
  private final String nobodyProof = encoder.encode(createTemporary().reveal());

  Passwords() {
    this(SLOT_WAIT);
  }

  /** 枠の待ちの長さを決める。テストが短くして使う。 */
  Passwords(Duration wait) {
    staffLimit = new ConcurrencyLimit(STAFF_VERIFY, wait);
    customerLimit = new ConcurrencyLimit(CUSTOMER_VERIFY, wait);
  }

  /** 担当者のパスワードの計算を、同時に 2 つまでに抑えて動かす。計算が CPU とつなぎを使い切らないようにする。 */
  <T> T runForStaff(Supplier<T> work) {
    return measured("staff", staffLimit, work);
  }

  /** 得意先のパスワードの計算を、担当者の枠とは別の枠（6）で、取引の外で動かす。 */
  <T> T runForCustomer(Supplier<T> work) {
    return measured("customer", customerLimit, work);
  }

  /** 枠の待ちと計算の時間を残す（passwords.verified）。パスワードの値は入れない。 */
  private static <T> T measured(String kind, ConcurrencyLimit limit, Supplier<T> work) {
    var asked = System.nanoTime();
    var started = new long[1];
    var result =
        limit.run(() -> {
          started[0] = System.nanoTime();
          return work.get();
        });
    var finished = System.nanoTime();
    LOG.atInfo()
        .addKeyValue("event", "passwords.verified")
        .addKeyValue("kind", kind)
        .addKeyValue("millis", Duration.ofNanos(finished - started[0]).toMillis())
        .addKeyValue("waitMillis", Duration.ofNanos(started[0] - asked).toMillis())
        .log("パスワードの計算が終わりました。");
    return result;
  }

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
