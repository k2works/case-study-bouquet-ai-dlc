package bouquet.accounts;

import bouquet.accounts.calculation.LoginAttemptRules;
import bouquet.accounts.calculation.LoginAttemptRules.State;
import bouquet.shared.database.SqlTime;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * ログインの試行の数え（NFR5.9）。メールアドレスそのものは置かず、SHA-256 の要約ごとに数える。登録のないメールアドレスも同じに数える。
 *
 * <p>確かめの前に数える。1 つの文で数えを進めるため、同時の試行は、必ず順に数えられる。
 */
@Repository
class LoginAttempts {
  private final JdbcClient jdbc;

  LoginAttempts(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  /** そろえた形のメールアドレスの要約（16 進数 64 文字）。 */
  static String digestOf(String normalizedEmail) {
    try {
      var digest = MessageDigest.getInstance("SHA-256");
      return HexFormat.of()
          .formatHex(digest.digest(normalizedEmail.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 が使えません。", e);
    }
  }

  /**
   * 試行を 1 回数え、数えた後の状態を返す。締め出しの間は、数えを進めても期限は延ばさない。期限が過ぎていれば、1 回から数え直す。
   *
   * <p>この文は 1 つの更新なので、同時に呼ばれても、数えが取りこぼされない。
   */
  State count(String emailDigest, Instant now) {
    var lockedUntil = SqlTime.toSql(now.plus(LoginAttemptRules.LOCK_TIME));
    return jdbc.sql(
            """
            /* accounts.countLoginAttempt */
            INSERT INTO customer_login_attempt AS a (email_digest, attempts, locked_until, updated_at)
            VALUES (:digest, 1, NULL, :now)
            ON CONFLICT (email_digest) DO UPDATE SET
              attempts = CASE
                WHEN a.locked_until IS NOT NULL AND a.locked_until <= :now THEN 1
                ELSE a.attempts + 1 END,
              locked_until = CASE
                WHEN a.locked_until IS NOT NULL AND a.locked_until <= :now THEN NULL
                WHEN a.locked_until IS NOT NULL THEN a.locked_until
                WHEN a.attempts + 1 >= :max THEN :lockedUntil
                ELSE NULL END,
              updated_at = :now
            RETURNING attempts, locked_until
            """)
        .param("digest", emailDigest)
        .param("now", SqlTime.toSql(now))
        .param("max", LoginAttemptRules.MAX_FAILURES)
        .param("lockedUntil", lockedUntil)
        .query((row, number) ->
            new State(row.getInt("attempts"), SqlTime.optional(row, "locked_until")))
        .single();
  }

  /** 成功したので、数えを 0 に戻す。 */
  void reset(String emailDigest) {
    jdbc.sql(
            "/* accounts.resetLoginAttempt */ DELETE FROM customer_login_attempt"
                + " WHERE email_digest = :digest")
        .param("digest", emailDigest)
        .update();
  }

  /** 期限切れの試行を、件数を区切って消す。ほかが押さえている行は飛ばす。 */
  int purgeExpired(Instant updatedBefore, int limit) {
    return jdbc.sql(
            """
            /* accounts.purgeLoginAttempts */
            DELETE FROM customer_login_attempt WHERE email_digest IN (
              SELECT email_digest FROM customer_login_attempt WHERE updated_at <= :before
              ORDER BY updated_at LIMIT :limit FOR UPDATE SKIP LOCKED)
            """)
        .param("before", SqlTime.toSql(updatedBefore))
        .param("limit", limit)
        .update();
  }
}
