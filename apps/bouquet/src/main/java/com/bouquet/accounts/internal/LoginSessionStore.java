package com.bouquet.accounts.internal;

import com.bouquet.accounts.parts.Operator;
import com.bouquet.shared.OperatorKind;
import com.bouquet.shared.Role;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** ログインの状態の読み書きです。 */
@Repository
class LoginSessionStore {

  private final JdbcClient jdbc;

  LoginSessionStore(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  void add(LoginSession session) {
    jdbc.sql(
            """
            insert into accounts.login_session
              (session_id, account_kind, account_id, last_activity_at)
            values (?, ?, ?, ?)
            """)
        .param(session.sessionId())
        .param(session.accountKind().name())
        .param(session.accountId())
        .param(session.lastActivityAt())
        .update();
  }

  void remove(String sessionId) {
    jdbc.sql("delete from accounts.login_session where session_id = ?").param(sessionId).update();
  }

  /** そのアカウントのログインの状態を、すべて消します。停止、再設定、消去が使います（BR31.2、BR32.1、BR33.2）。 */
  void removeAllOf(OperatorKind kind, long accountId) {
    jdbc.sql("delete from accounts.login_session where account_kind = ? and account_id = ?")
        .param(kind.name())
        .param(accountId)
        .update();
  }

  /**
   * ログインの状態を、最新の氏名と役割を付けて、1 回の問い合わせで読みます。
   *
   * <p>切れたログインと、停止されたスタッフのログインも、見分けられる形で返します。使えるかどうかは {@link SessionGuard} が決めます。
   */
  Optional<LoginState> find(String sessionId) {
    return jdbc.sql(
            """
            select s.account_kind, s.account_id, s.last_activity_at,
              coalesce(c.name, m.name) as name, coalesce(m.active, true) as active,
              array(
                select r.role from accounts.staff_role r where r.staff_id = m.staff_id
              ) as roles
            from accounts.login_session s
              left join accounts.customer c
                on s.account_kind = 'CUSTOMER' and c.customer_id = s.account_id
              left join accounts.staff_member m
                on s.account_kind = 'STAFF' and m.staff_id = s.account_id
            where s.session_id = ? and coalesce(c.customer_id, m.staff_id) is not null
            """)
        .param(sessionId)
        .query((row, rowNumber) -> stateOf(row))
        .optional();
  }

  /**
   * 最後の操作の日時を書き直し、期限を延ばします（BR10.2）。
   *
   * <p>前の日時へは戻さず、1 秒未満の操作では書かず、切れたものは延ばしません。ほかの操作が同じ行を使っていれば、その操作が延ばしているので、待たずに飛ばします。
   */
  void recordActivity(String sessionId, OffsetDateTime now) {
    jdbc.sql(
            """
            update accounts.login_session set last_activity_at = :now
            where session_id in (
              select session_id from accounts.login_session
              where session_id = :sessionId
                and last_activity_at <= :writableBefore and last_activity_at > :expiredAt
              for update skip locked
            )
            """)
        .param("now", now)
        .param("sessionId", sessionId)
        .param("writableBefore", now.minus(LoginRules.ACTIVITY_STEP))
        .param("expiredAt", now.minus(LoginRules.SESSION_LIFETIME))
        .update();
  }

  /** 期限から 24 時間以上たったログインの状態を、古い順に、決まった数まで消します。使われている行は飛ばします（BR10.7）。 */
  int removeOld(OffsetDateTime now) {
    return jdbc.sql(
            """
            with old as materialized (
              select session_id from accounts.login_session
              where last_activity_at <= ?
              order by last_activity_at limit ? for update skip locked
            )
            delete from accounts.login_session s using old where s.session_id = old.session_id
            """)
        .param(now.minus(LoginRules.SESSION_KEPT))
        .param(LoginRules.CLEANUP_LIMIT)
        .update();
  }

  private static LoginState stateOf(ResultSet row) throws SQLException {
    Set<Role> roles =
        Arrays.stream((String[]) row.getArray("roles").getArray())
            .map(Role::valueOf)
            .collect(Collectors.toUnmodifiableSet());
    Operator operator =
        new Operator(
            OperatorKind.valueOf(row.getString("account_kind")),
            row.getLong("account_id"),
            row.getString("name"),
            roles);
    return new LoginState(
        operator,
        row.getBoolean("active"),
        row.getObject("last_activity_at", OffsetDateTime.class));
  }
}
