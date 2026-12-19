package bouquet.operationlog;

import bouquet.shared.Actor;
import bouquet.shared.TimeOrderedIds;
import bouquet.shared.database.SqlTime;
import java.time.Clock;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** 操作の記録（K3）。足すことだけができ、変えることと消すことの入口を作らない（BR7.2）。 */
@Service
public class OperationLog {
  private final JdbcClient jdbc;
  private final TimeOrderedIds ids;
  private final Clock clock;

  OperationLog(JdbcClient jdbc, TimeOrderedIds ids, Clock clock) {
    this.jdbc = jdbc;
    this.ids = ids;
    this.clock = clock;
  }

  /**
   * 記録を 1 件足す。
   *
   * <p>変更と同じまとまりの中で呼ぶ。足せなければ例外になり、変更も行われない（BR1.7）。
   */
  public void appendEntry(Actor actor, NewEntry entry) {
    if (!TransactionSynchronizationManager.isActualTransactionActive()) {
      throw new IllegalStateException("操作の記録は、変更と同じまとまりの中で足してください。");
    }
    if (actor.kind() == Actor.Kind.CUSTOMER) {
      throw new IllegalArgumentException("得意先の操作は、操作の記録に残しません。");
    }
    jdbc.sql(
            """
            /* operationlog.appendEntry */
            INSERT INTO operation_entry
              (entry_id, occurred_at, actor_kind, staff_id, operation_kind, target_kind, target_id,
               order_number, customer_id, content, personal_content)
            VALUES
              (:entryId, :occurredAt, :actorKind, :staffId, :operationKind, :targetKind, :targetId,
               :orderNumber, :customerId, :content, :personalContent)
            """)
        .param("entryId", ids.next())
        .param("occurredAt", SqlTime.toSql(clock.instant()))
        .param("actorKind", actor.isStaff() ? "staff" : "system")
        .param("staffId", actor.isStaff() ? actor.id() : null)
        .param("operationKind", entry.operationKind())
        .param("targetKind", entry.targetKind())
        .param("targetId", entry.targetId())
        .param("orderNumber", entry.orderNumber())
        .param("customerId", entry.customerId())
        .param("content", entry.content())
        .param("personalContent", entry.personalContent())
        .update();
  }
}
