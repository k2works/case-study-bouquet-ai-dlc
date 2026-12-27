package bouquet.accounts;

import bouquet.shared.database.SqlTime;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** 得意先とそのログインの状態の読み書き。 */
@Repository
class CustomerStore {
  private final JdbcClient jdbc;

  CustomerStore(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  /** 得意先を足す。メールアドレスが使えるものと重なれば、何もせず false を返す（同時の登録は 1 件だけが通る）。 */
  boolean insert(
      String customerId, String name, String email, String passwordProof, Instant createdAt) {
    return jdbc.sql(
                """
                /* accounts.insertCustomer */
                INSERT INTO customer (customer_id, name, email, password_proof, created_at)
                VALUES (:id, :name, :email, :proof, :createdAt)
                ON CONFLICT (email) WHERE anonymized_at IS NULL DO NOTHING
                """)
            .param("id", customerId)
            .param("name", name)
            .param("email", email)
            .param("proof", passwordProof)
            .param("createdAt", SqlTime.toSql(createdAt))
            .update()
        == 1;
  }

  Optional<Customer> find(String customerId) {
    return jdbc.sql("/* accounts.findCustomer */ SELECT * FROM customer WHERE customer_id = :id")
        .param("id", customerId)
        .query((row, number) -> customerOf(row))
        .optional();
  }

  /** そろえた形のメールアドレスで、使える得意先を探す。 */
  Optional<Customer> findByEmail(String normalizedEmail) {
    return jdbc.sql(
            "/* accounts.findCustomerByEmail */ SELECT * FROM customer"
                + " WHERE email = :email AND anonymized_at IS NULL")
        .param("email", normalizedEmail)
        .query((row, number) -> customerOf(row))
        .optional();
  }

  /** 得意先の行を、まとまりが終わるまで押さえる。 */
  Optional<Customer> lock(String customerId) {
    return jdbc.sql(
            "/* accounts.lockCustomer */ SELECT * FROM customer WHERE customer_id = :id FOR UPDATE")
        .param("id", customerId)
        .query((row, number) -> customerOf(row))
        .optional();
  }

  List<CustomerName> findNames(Collection<String> customerIds) {
    return jdbc.sql(
            "/* accounts.findCustomerNames */ SELECT customer_id, name, anonymized_at FROM customer"
                + " WHERE customer_id IN (:ids) ORDER BY customer_id")
        .param("ids", customerIds)
        .query((row, number) ->
            new CustomerName(
                row.getString("customer_id"),
                row.getString("name"),
                row.getObject("anonymized_at") != null))
        .list();
  }

  /** 氏名の一部で探す。LIKE の記号は文字として扱う。 */
  List<String> findIdsByName(String escapedPart, int limit) {
    return jdbc.sql(
            "/* accounts.findCustomersByName */ SELECT customer_id FROM customer"
                + " WHERE name LIKE :pattern ESCAPE '\\' ORDER BY customer_id LIMIT :limit")
        .param("pattern", "%" + escapedPart + "%")
        .param("limit", limit)
        .query(String.class)
        .list();
  }

  List<Customer> findAll(Collection<String> customerIds) {
    return jdbc.sql(
            "/* accounts.findCustomers */ SELECT * FROM customer WHERE customer_id IN (:ids)"
                + " ORDER BY customer_id")
        .param("ids", customerIds)
        .query((row, number) -> customerOf(row))
        .list();
  }

  /** パスワードを置き換える。版を進める（NFR8.7: 版を進めるのは、パスワードの置き換えなど 4 つだけ）。 */
  void replacePassword(String customerId, String proof, @Nullable Instant temporaryExpiresAt) {
    jdbc.sql(
            """
            /* accounts.replaceCustomerPassword */
            UPDATE customer
            SET password_proof = :proof, is_temporary = :isTemporary,
                temporary_expires_at = :expiresAt, version = version + 1
            WHERE customer_id = :id
            """)
        .param("proof", proof)
        .param("isTemporary", temporaryExpiresAt != null)
        .param(
            "expiresAt", SqlTime.toSql(temporaryExpiresAt), java.sql.Types.TIMESTAMP_WITH_TIMEZONE)
        .param("id", customerId)
        .update();
  }

  /** 今の取引の中だけ、行の押さえを待つ時間を短くする。 */
  void limitLockWait(java.time.Duration wait) {
    jdbc.sql("SET LOCAL lock_timeout = '" + wait.toMillis() + "ms'").update();
  }

  /** 得意先を使えない状態にする（個人情報を消す求めの間だけ）。版は進めない。 */
  void deactivate(String customerId) {
    jdbc.sql(
            "/* accounts.deactivateCustomer */ UPDATE customer SET is_active = false"
                + " WHERE customer_id = :id")
        .param("id", customerId)
        .update();
  }

  /** 得意先を使える状態に戻す。版を 1 進める。 */
  void activate(String customerId) {
    jdbc.sql(
            "/* accounts.activateCustomer */ UPDATE customer SET is_active = true,"
                + " version = version + 1 WHERE customer_id = :id")
        .param("id", customerId)
        .update();
  }

  /** 氏名、メールアドレス、パスワードの情報を消す。版を 1 進める（BR46.3）。 */
  void anonymize(String customerId, Instant at) {
    jdbc.sql(
            """
            /* accounts.anonymizeCustomer */
            UPDATE customer
            SET name = NULL, email = NULL, password_proof = NULL, is_active = false,
                is_temporary = false, temporary_expires_at = NULL, anonymized_at = :at,
                version = version + 1
            WHERE customer_id = :id AND anonymized_at IS NULL
            """)
        .param("id", customerId)
        .param("at", SqlTime.toSql(at))
        .update();
  }

  /** 同じパスワードを、新しい強さの形に置き換える。版は進めない。 */
  void upgradeProof(String customerId, String proof) {
    jdbc.sql(
            "/* accounts.upgradeCustomerProof */ UPDATE customer SET password_proof = :proof"
                + " WHERE customer_id = :id")
        .param("proof", proof)
        .param("id", customerId)
        .update();
  }

  // ---- ログインの状態 ----

  void insertSession(String sessionHash, String customerId, Instant now) {
    jdbc.sql(
            """
            /* accounts.insertCustomerSession */
            INSERT INTO customer_session (session_hash, customer_id, started_at, last_used_at)
            VALUES (:hash, :id, :now, :now)
            """)
        .param("hash", sessionHash)
        .param("id", customerId)
        .param("now", SqlTime.toSql(now))
        .update();
  }

  /** ログインと、その得意先を読む。 */
  Optional<CustomerSession> findSession(String sessionHash) {
    return jdbc.sql(
            """
            /* accounts.findCustomerSession */
            SELECT c.*, s.last_used_at
            FROM customer_session s JOIN customer c ON c.customer_id = s.customer_id
            WHERE s.session_hash = :hash
            """)
        .param("hash", sessionHash)
        .query((row, number) ->
            new CustomerSession(customerOf(row), SqlTime.required(row, "last_used_at")))
        .optional();
  }

  boolean touchSession(String sessionHash, Instant now) {
    return jdbc.sql(
                """
                /* accounts.touchCustomerSession */
                UPDATE customer_session SET last_used_at = greatest(last_used_at, :now)
                WHERE session_hash = :hash
                """)
            .param("now", SqlTime.toSql(now))
            .param("hash", sessionHash)
            .update()
        == 1;
  }

  /** ログインを終える。終えた得意先の番号を返す。すでになければ空。 */
  Optional<String> deleteSession(String sessionHash) {
    return jdbc.sql(
            "/* accounts.deleteCustomerSession */ DELETE FROM customer_session"
                + " WHERE session_hash = :hash RETURNING customer_id")
        .param("hash", sessionHash)
        .query(String.class)
        .optional();
  }

  int deleteSessionsOf(String customerId) {
    return jdbc.sql(
            "/* accounts.deleteCustomerSessionsOf */ DELETE FROM customer_session"
                + " WHERE customer_id = :id")
        .param("id", customerId)
        .update();
  }

  /** その得意先の、期限が切れたログインを片付ける。 */
  int deleteIdleSessionsOf(String customerId, Instant lastUsedUntil) {
    return jdbc.sql(
            "/* accounts.deleteIdleCustomerSessionsOf */ DELETE FROM customer_session"
                + " WHERE customer_id = :id AND last_used_at <= :until")
        .param("id", customerId)
        .param("until", SqlTime.toSql(lastUsedUntil))
        .update();
  }

  /** 期限切れのログインを、件数を区切って消す。ほかが押さえている行は飛ばす。 */
  int purgeSessions(Instant lastUsedUntil, int limit) {
    return jdbc.sql(
            """
            /* accounts.purgeCustomerSessions */
            DELETE FROM customer_session WHERE session_hash IN (
              SELECT session_hash FROM customer_session WHERE last_used_at <= :until
              ORDER BY last_used_at LIMIT :limit FOR UPDATE SKIP LOCKED)
            """)
        .param("until", SqlTime.toSql(lastUsedUntil))
        .param("limit", limit)
        .update();
  }

  private static Customer customerOf(ResultSet row) throws SQLException {
    return new Customer(
        row.getString("customer_id"),
        row.getString("name"),
        row.getString("email"),
        row.getString("password_proof"),
        row.getBoolean("is_temporary"),
        SqlTime.optional(row, "temporary_expires_at"),
        row.getBoolean("is_active"),
        SqlTime.optional(row, "anonymized_at"),
        row.getInt("version"),
        SqlTime.required(row, "created_at"));
  }
}
