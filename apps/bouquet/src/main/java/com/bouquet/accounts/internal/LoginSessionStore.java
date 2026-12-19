package com.bouquet.accounts.internal;

import com.bouquet.accounts.parts.Operator;
import com.bouquet.shared.OperatorKind;
import com.bouquet.shared.Role;
import java.sql.ResultSet;
import java.sql.SQLException;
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

  /** ログインの状態から、最新の氏名と役割を付けた操作者を、1 回の問い合わせで求めます。 */
  Optional<Operator> findOperator(String sessionId) {
    return jdbc.sql(
            """
            select s.account_kind, s.account_id, coalesce(c.name, m.name) as name,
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
        .query((row, rowNumber) -> operatorOf(row))
        .optional();
  }

  private static Operator operatorOf(ResultSet row) throws SQLException {
    Set<Role> roles =
        Arrays.stream((String[]) row.getArray("roles").getArray())
            .map(Role::valueOf)
            .collect(Collectors.toUnmodifiableSet());
    return new Operator(
        OperatorKind.valueOf(row.getString("account_kind")),
        row.getLong("account_id"),
        row.getString("name"),
        roles);
  }
}
