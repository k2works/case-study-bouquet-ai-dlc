package com.example.bouquet.staffaccess.infrastructure;

import com.example.bouquet.staffaccess.domain.StaffSession;
import com.example.bouquet.staffaccess.domain.StaffSessionRepository;
import java.time.OffsetDateTime;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** ログイン中の状態を H2 の表に保存する。 */
@Repository
public class JdbcStaffSessionRepository implements StaffSessionRepository {

  private final JdbcClient client;

  /** 保存先とのつなぎを受け取る。 */
  public JdbcStaffSessionRepository(JdbcClient client) {
    this.client = client;
  }

  @Override
  public Optional<StaffSession> find(String sessionHash) {
    return client
        .sql(
            """
            SELECT session_hash, login_name, last_operated_at
              FROM staff_session
             WHERE session_hash = :sessionHash
            """)
        .param("sessionHash", sessionHash)
        .query((row, number) ->
            new StaffSession(
                row.getString("session_hash"),
                row.getString("login_name"),
                row.getObject("last_operated_at", OffsetDateTime.class)))
        .optional();
  }

  @Override
  public void add(StaffSession session) {
    client
        .sql(
            """
            INSERT INTO staff_session (session_hash, login_name, last_operated_at)
            VALUES (:sessionHash, :loginName, :lastOperatedAt)
            """)
        .param("sessionHash", session.sessionHash())
        .param("loginName", session.loginName())
        .param("lastOperatedAt", session.lastOperatedAt())
        .update();
  }

  @Override
  public void updateLastOperatedAt(String sessionHash, OffsetDateTime lastOperatedAt) {
    client
        .sql(
            """
            UPDATE staff_session SET last_operated_at = :lastOperatedAt
             WHERE session_hash = :sessionHash
            """)
        .param("lastOperatedAt", lastOperatedAt)
        .param("sessionHash", sessionHash)
        .update();
  }

  @Override
  public void delete(String sessionHash) {
    client
        .sql("DELETE FROM staff_session WHERE session_hash = :sessionHash")
        .param("sessionHash", sessionHash)
        .update();
  }

  @Override
  public void deleteAll() {
    client.sql("DELETE FROM staff_session").update();
  }

  @Override
  public int deleteOlderThan(OffsetDateTime threshold) {
    return client
        .sql("DELETE FROM staff_session WHERE last_operated_at <= :threshold")
        .param("threshold", threshold)
        .update();
  }

  @Override
  public int deleteByLoginName(String loginName) {
    return client
        .sql("DELETE FROM staff_session WHERE login_name = :loginName")
        .param("loginName", loginName)
        .update();
  }
}
