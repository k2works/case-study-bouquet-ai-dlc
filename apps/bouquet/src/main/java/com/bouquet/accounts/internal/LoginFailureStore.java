package com.bouquet.accounts.internal;

import com.bouquet.shared.OperatorKind;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.OptionalInt;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** ログインの失敗の記録の読み書きです。メールアドレスは、{@link EmailKeys} で変えた値で受け取ります。 */
@Repository
class LoginFailureStore {

  private final JdbcClient jdbc;

  LoginFailureStore(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  /**
   * 1 回失敗したと数え、続けて何回目かを返します。停止中なら、何も変えずに空を返します（BR9.1、BR9.3）。
   *
   * <p>1 つの命令なので、同じアドレスに同時に届いても、データベースが 1 つずつ扱い、数え落としません（NFR4.8）。
   */
  OptionalInt count(OperatorKind kind, String emailKey, OffsetDateTime now) {
    Optional<Integer> counted =
        jdbc.sql(
                """
                insert into accounts.login_failure as f
                  (account_kind, email_key, failed_count, last_failed_at)
                values (:kind, :emailKey, 1, :now)
                on conflict (account_kind, email_key) do update
                  set failed_count =
                        case when f.locked_until <= :now or f.last_failed_at <= :forgottenAt then 1
                          else f.failed_count + 1 end,
                      last_failed_at = :now,
                      locked_until =
                        case when f.locked_until is null and f.last_failed_at > :forgottenAt
                            and f.failed_count + 1 = :failuresToLock then :lockedUntil end
                  where f.locked_until is null or f.locked_until <= :now
                returning failed_count
                """)
            .param("kind", kind.name())
            .param("emailKey", emailKey)
            .param("now", now)
            .param("forgottenAt", now.minus(LoginRules.FAILURE_KEPT))
            .param("failuresToLock", LoginRules.FAILURES_TO_LOCK)
            .param("lockedUntil", now.plus(LoginRules.LOCK))
            .query(Integer.class)
            .optional();
    return counted.map(OptionalInt::of).orElseGet(OptionalInt::empty);
  }

  /** 記録を 1 件だけ消します。停止も解けます（BR9.3、NFR7.2）。 */
  void remove(OperatorKind kind, String emailKey) {
    jdbc.sql("delete from accounts.login_failure where account_kind = ? and email_key = ?")
        .param(kind.name())
        .param(emailKey)
        .update();
  }

  /** 最後の失敗から 24 時間以上たった記録を、古い順に、決まった数まで消します。使われている行は飛ばします（BR10.7）。 */
  int removeOld(OffsetDateTime now) {
    return jdbc.sql(
            """
            with old as materialized (
              select account_kind, email_key from accounts.login_failure
              where last_failed_at <= ?
              order by last_failed_at limit ? for update skip locked
            )
            delete from accounts.login_failure f using old
            where f.account_kind = old.account_kind and f.email_key = old.email_key
            """)
        .param(now.minus(LoginRules.FAILURE_KEPT))
        .param(LoginRules.CLEANUP_LIMIT)
        .update();
  }
}
