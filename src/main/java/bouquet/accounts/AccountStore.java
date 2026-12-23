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
  /** 使える管理者の数を変える操作と、最初の管理者を作る命令が、1 つずつ進むための鍵。 */
  private static final long ADMINISTRATION_LOCK = 2_026_040_101L;

  private final JdbcClient jdbc;

  AccountStore(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  // ---- 担当者 ----

  void lockAdministration() {
    jdbc.sql("/* accounts.lockAdministration */ SELECT pg_advisory_xact_lock(:key)")
        .param("key", ADMINISTRATION_LOCK)
        .query(row -> {});
  }

  boolean existsAdmin() {
    return jdbc.sql(
            "/* accounts.existsAdmin */ SELECT EXISTS (SELECT 1 FROM staff_member WHERE is_admin)")
        .query(Boolean.class)
        .single();
  }

  /** 仮のパスワードで登録する。同じ担当者 ID があれば、何もせず false を返す。 */
  boolean insertStaff(
      String staffId,
      String name,
      boolean isAdmin,
      String passwordProof,
      Instant expiresAt,
      StaffMembers.Update update) {
    return jdbc.sql(
                """
                /* accounts.insertStaff */
                INSERT INTO staff_member
                  (staff_id, name, is_admin, password_proof, is_temporary, temporary_expires_at,
                   updated_by, updated_at)
                VALUES
                  (:staffId, :name, :isAdmin, :proof, true, :expiresAt, :updatedBy, :updatedAt)
                ON CONFLICT (staff_id) DO NOTHING
                """)
            .param("staffId", staffId)
            .param("name", name)
            .param("isAdmin", isAdmin)
            .param("proof", passwordProof)
            .param("expiresAt", SqlTime.toSql(expiresAt))
            .param("updatedBy", update.staffId())
            .param("updatedAt", SqlTime.toSql(update.time()))
            .update()
        == 1;
  }

  void updateStaff(String staffId, String name, boolean isAdmin, StaffMembers.Update update) {
    jdbc.sql(
            """
            /* accounts.updateStaff */
            UPDATE staff_member
            SET name = :name, is_admin = :isAdmin,
                version = version + 1, updated_by = :updatedBy, updated_at = :updatedAt
            WHERE staff_id = :staffId
            """)
        .param("name", name)
        .param("isAdmin", isAdmin)
        .param("updatedBy", update.staffId())
        .param("updatedAt", SqlTime.toSql(update.time()))
        .param("staffId", staffId)
        .update();
  }

  void setActive(String staffId, boolean isActive, StaffMembers.Update update) {
    jdbc.sql(
            """
            /* accounts.setActive */
            UPDATE staff_member
            SET is_active = :isActive,
                version = version + 1, updated_by = :updatedBy, updated_at = :updatedAt
            WHERE staff_id = :staffId
            """)
        .param("isActive", isActive)
        .param("updatedBy", update.staffId())
        .param("updatedAt", SqlTime.toSql(update.time()))
        .param("staffId", staffId)
        .update();
  }

  /** 停止していない管理者の数。 */
  int countActiveAdmins() {
    return jdbc.sql(
            "/* accounts.countActiveAdmins */ SELECT count(*) FROM staff_member"
                + " WHERE is_admin AND is_active")
        .query(Integer.class)
        .single();
  }

  int countStaff() {
    return jdbc.sql("/* accounts.countStaff */ SELECT count(*) FROM staff_member")
        .query(Integer.class)
        .single();
  }

  List<StaffRecord> listStaff(int offset, int limit) {
    return jdbc.sql(
            "/* accounts.listStaff */ SELECT * FROM staff_member"
                + " ORDER BY staff_id LIMIT :limit OFFSET :offset")
        .param("limit", limit)
        .param("offset", offset)
        .query((row, number) -> staffOf(row).toRecord())
        .list();
  }

  /** 一覧で、その担当者より前にある件数。 */
  int positionOfStaff(String staffId) {
    return jdbc.sql(
            "/* accounts.positionOfStaff */ SELECT count(*) FROM staff_member"
                + " WHERE staff_id < :staffId")
        .param("staffId", staffId)
        .query(Integer.class)
        .single();
  }

  Optional<StaffMember> findStaff(String staffId) {
    return jdbc.sql("/* accounts.findStaff */ SELECT * FROM staff_member WHERE staff_id = :staffId")
        .param("staffId", staffId)
        .query((row, number) -> staffOf(row))
        .optional();
  }

  /** いくつかの担当者の行を、担当者 ID の順に、まとまりが終わるまで押さえる。ない ID は含めない。 */
  List<StaffMember> lockStaff(Collection<String> staffIds) {
    return jdbc.sql(
            "/* accounts.lockStaffMembers */ SELECT * FROM staff_member"
                + " WHERE staff_id IN (:staffIds) ORDER BY staff_id FOR UPDATE")
        .param("staffIds", staffIds)
        .query((row, number) -> staffOf(row))
        .list();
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

  List<StaffChoice> findChoices() {
    return jdbc.sql(
            "/* accounts.findChoices */ SELECT staff_id, name, is_active FROM staff_member"
                + " ORDER BY staff_id")
        .query((row, number) ->
            new StaffChoice(
                row.getString("staff_id"), row.getString("name"), row.getBoolean("is_active")))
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
  void replacePassword(
      String staffId,
      String proof,
      @Nullable Instant temporaryExpiresAt,
      StaffMembers.Update update) {
    jdbc.sql(
            """
            /* accounts.replacePassword */
            UPDATE staff_member
            SET password_proof = :proof, is_temporary = :isTemporary,
                temporary_expires_at = :expiresAt, failed_count = 0, locked_until = NULL,
                version = version + 1, updated_by = :updatedBy, updated_at = :updatedAt
            WHERE staff_id = :staffId
            """)
        .param("updatedBy", update.staffId())
        .param("updatedAt", SqlTime.toSql(update.time()))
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
        row.getBoolean("is_active"),
        row.getInt("version"),
        row.getString("updated_by"),
        SqlTime.optional(row, "updated_at"));
  }
}
