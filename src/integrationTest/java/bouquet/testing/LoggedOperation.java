package bouquet.testing;

import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;

/** 保存された操作の記録。 */
public record LoggedOperation(
    String actorKind, String staffId, String operationKind, String targetId, String content) {

  /** 足した順に読む。 */
  public static List<LoggedOperation> readAll(JdbcClient jdbc) {
    return jdbc.sql(
            "SELECT actor_kind, staff_id, operation_kind, target_id, content"
                + " FROM operation_entry ORDER BY entry_id")
        .query((row, number) ->
            new LoggedOperation(
                row.getString(1),
                row.getString(2),
                row.getString(3),
                row.getString(4),
                row.getString(5)))
        .list();
  }
}
