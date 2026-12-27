package bouquet.accounts;

import bouquet.shared.database.SqlTime;
import java.time.Instant;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** 休止の表（service_state。1 行）の読み書きと、全員のログインの状態の削除。 */
@Repository
class ServiceStateStore {
  private final JdbcClient jdbc;

  ServiceStateStore(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  ServiceState read() {
    return jdbc.sql(
            "/* accounts.readServiceState */ SELECT is_suspended, reason, changed_at"
                + " FROM service_state WHERE service_state_id = 'service'")
        .query((row, number) ->
            new ServiceState(
                row.getBoolean("is_suspended"),
                row.getString("reason"),
                SqlTime.required(row, "changed_at")))
        .single();
  }

  /** 行を押さえて読む。休止の始まりと終わりが重ならないようにする。 */
  ServiceState lock() {
    return jdbc.sql(
            "/* accounts.lockServiceState */ SELECT is_suspended, reason, changed_at"
                + " FROM service_state WHERE service_state_id = 'service' FOR UPDATE")
        .query((row, number) ->
            new ServiceState(
                row.getBoolean("is_suspended"),
                row.getString("reason"),
                SqlTime.required(row, "changed_at")))
        .single();
  }

  void write(boolean isSuspended, String reason, Instant now) {
    jdbc.sql(
            "/* accounts.writeServiceState */ UPDATE service_state SET is_suspended = :suspended,"
                + " reason = :reason, changed_at = :now WHERE service_state_id = 'service'")
        .param("suspended", isSuspended)
        .param("reason", isSuspended ? reason : null, java.sql.Types.VARCHAR)
        .param("now", SqlTime.toSql(now))
        .update();
  }

  int deleteAllStaffSessions() {
    return jdbc.sql("/* accounts.deleteAllStaffSessions */ DELETE FROM login_session").update();
  }

  int deleteAllCustomerSessions() {
    return jdbc.sql("/* accounts.deleteAllCustomerSessions */ DELETE FROM customer_session")
        .update();
  }
}
