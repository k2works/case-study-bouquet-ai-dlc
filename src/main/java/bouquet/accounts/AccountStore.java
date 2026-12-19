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

/** 担当者とログインの読み書き。 */
@Repository
class AccountStore {
  /** 最初の管理者を作る命令どうしが、順番を待つための鍵。 */
  private static final long FIRST_ADMIN_LOCK = 2_026_040_101L;

  private final JdbcClient jdbc;

  AccountStore(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  // ---- 担当者 ----

  void lockFirstAdmin() {
    jdbc.sql("/* accounts.lockFirstAdmin */ SELECT pg_advisory_xact_lock(:key)")
        .param("key", FIRST_ADMIN_LOCK)
        .query(row -> {});
  }

  boolean existsAdmin() {
    return jdbc.sql(
            "/* accounts.existsAdmin */ SELECT EXISTS (SELECT 1 FROM staff_member WHERE is_admin)")
        .query(Boolean.class)
        .single();
  }

  boolean insertAdmin(String staffId, String name, String passwordProof, Instant expiresAt) {
    return jdbc.sql(
                """
                /* accounts.insertAdmin */
                INSERT INTO staff_member
                  (staff_id, name, is_admin, password_proof, is_temporary, temporary_expires_at)
                VALUES (:staffId, :name, true, :proof, true, :expiresAt)
                ON CONFLICT (staff_id) DO NOTHING
                """)
            .param("staffId", staffId)
            .param("name", name)
            .param("proof", passwordProof)
            .param("expiresAt", SqlTime.toSql(expiresAt))
            .update()
        == 1;
  }

  /** 担当者の行を、まとまりが終わるまで押さえる。同じ担当者のログインを、1 つずつ順に数えるため。 */
  Optional<StaffMember> lockStaff(String staffId) {
    return jdbc.sql(
            "/* accounts.lockStaff */ SELECT * FROM staff_member"
                + " WHERE staff_id = :staffId FOR UPDATE")
        .param("staffId", staffId)
        .query((row, number) -> staffOf(row))
        .optional();
  }

  List<DisplayName> findNames(Collection<String> staffIds) {
    return jdbc.sql(
            "/* accounts.findNames */ SELECT staff_id, name FROM staff_member"
                + " WHERE staff_id IN (:staffIds) ORDER BY staff_id")
        .param("staffIds", staffIds)
        .query((row, number) -> new DisplayName(row.getString("staff_id"), row.getString("name")))
        .list();
  }

  void updateFailures(String staffId, int failedCount, @Nullable Instant lockedUntil) {
    jdbc.sql(
            """
            /* accounts.updateFailures */
            UPDATE staff_member SET failed_count = :failedCount, locked_until = :lockedUntil
            WHERE staff_id = :staffId
            """)
        .param("failedCount", failedCount)
        .param("lockedUntil", SqlTime.toSql(lockedUntil), java.sql.Types.TIMESTAMP_WITH_TIMEZONE)
        .param("staffId", staffId)
        .update();
  }

  /**
   * パスワードを置き換え、失敗の回数と停止を解く。
   *
   * @param temporaryExpiresAt 仮のパスワードの期限。担当者が決めたものなら null
   */
  void replacePassword(String staffId, String proof, @Nullable Instant temporaryExpiresAt) {
    jdbc.sql(
            """
            /* accounts.replacePassword */
            UPDATE staff_member
            SET password_proof = :proof, is_temporary = :isTemporary,
                temporary_expires_at = :expiresAt, failed_count = 0, locked_until = NULL,
                version = version + 1
            WHERE staff_id = :staffId
            """)
        .param("proof", proof)
        .param("isTemporary", temporaryExpiresAt != null)
        .param(
            "expiresAt", SqlTime.toSql(temporaryExpiresAt), java.sql.Types.TIMESTAMP_WITH_TIMEZONE)
        .param("staffId", staffId)
        .update();
  }

  /** 同じパスワードを、新しい強さの形に置き換える。 */
  void upgradeProof(String staffId, String proof) {
    jdbc.sql(
            "/* accounts.upgradeProof */ UPDATE staff_member SET password_proof = :proof"
                + " WHERE staff_id = :staffId")
        .param("proof", proof)
        .param("staffId", staffId)
        .update();
  }

  // ---- ログイン ----

  void insertSession(String sessionHash, String staffId, Instant now) {
    jdbc.sql(
            """
            /* accounts.insertSession */
            INSERT INTO login_session
              (session_hash, account_kind, account_id, started_at, last_used_at)
            VALUES (:hash, 'staff', :staffId, :now, :now)
            """)
        .param("hash", sessionHash)
        .param("staffId", staffId)
        .param("now", SqlTime.toSql(now))
        .update();
  }

  /** ログインと、その担当者を読む。 */
  Optional<StaffSession> findSession(String sessionHash) {
    return jdbc.sql(
            """
            /* accounts.findSession */
            SELECT m.*, s.last_used_at
            FROM login_session s JOIN staff_member m ON m.staff_id = s.account_id
            WHERE s.session_hash = :hash AND s.account_kind = 'staff'
            """)
        .param("hash", sessionHash)
        .query(
            (row, number) -> new StaffSession(staffOf(row), SqlTime.required(row, "last_used_at")))
        .optional();
  }

  /**
   * 最後に使った時刻を進める。
   *
   * @return ログインが残っていたか。読んだ後に、ほかの操作が終えていることがある
   */
  boolean touchSession(String sessionHash, Instant now) {
    return jdbc.sql(
                """
                /* accounts.touchSession */
                UPDATE login_session SET last_used_at = greatest(last_used_at, :now)
                WHERE session_hash = :hash
                """)
            .param("now", SqlTime.toSql(now))
            .param("hash", sessionHash)
            .update()
        == 1;
  }

  /** ログインを終える。終えた担当者の ID を返す。すでになければ空。 */
  Optional<String> deleteSession(String sessionHash) {
    return jdbc.sql(
            "/* accounts.deleteSession */ DELETE FROM login_session"
                + " WHERE session_hash = :hash AND account_kind = 'staff' RETURNING account_id")
        .param("hash", sessionHash)
        .query(String.class)
        .optional();
  }

  int deleteSessionsOf(String staffId) {
    return jdbc.sql(
            "/* accounts.deleteSessionsOf */ DELETE FROM login_session"
                + " WHERE account_kind = 'staff' AND account_id = :staffId")
        .param("staffId", staffId)
        .update();
  }

  /** その担当者の、期限が切れたログインを片付ける。 */
  int deleteIdleSessionsOf(String staffId, Instant lastUsedUntil) {
    return jdbc.sql(
            "/* accounts.deleteIdleSessionsOf */ DELETE FROM login_session"
                + " WHERE account_kind = 'staff' AND account_id = :staffId"
                + " AND last_used_at <= :lastUsedUntil")
        .param("staffId", staffId)
        .param("lastUsedUntil", SqlTime.toSql(lastUsedUntil))
        .update();
  }

  private static StaffMember staffOf(ResultSet row) throws SQLException {
    return new StaffMember(
        row.getString("staff_id"),
        row.getString("name"),
        row.getBoolean("is_admin"),
        row.getString("password_proof"),
        row.getBoolean("is_temporary"),
        SqlTime.optional(row, "temporary_expires_at"),
        row.getInt("failed_count"),
        SqlTime.optional(row, "locked_until"),
        row.getBoolean("is_active"));
  }
}
