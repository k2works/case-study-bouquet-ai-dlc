package bouquet.operationlog;

import bouquet.shared.Actor;
import bouquet.shared.BusinessCalendar;
import bouquet.shared.Page;
import bouquet.shared.TimeOrderedIds;
import bouquet.shared.database.SqlTime;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** 操作の記録（K3）。足すことと探すことだけができ、変えることと消すことの入口を作らない（BR7.2、BR12.2）。 */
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
        .param("actorKind", codeOf(actor.kind()))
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

  /**
   * 注文番号か得意先の番号で選んだ記録の個人情報だけを、元に戻せない形で空にし、消した日時を入れる（BR45.2、BR46.3）。
   *
   * <p>内容、日時、担当者、種類、対象は変えない。個人情報が残っているものだけを数える。何度呼んでも結果は同じ。呼び元は privacy だけ。
   *
   * @return 今回空にした件数
   */
  public int anonymizeEntries(Collection<String> orderNumbers, @Nullable String customerId) {
    if (orderNumbers.isEmpty() && customerId == null) {
      return 0;
    }
    return jdbc.sql(
            """
            /* operationlog.anonymizeEntries */
            UPDATE operation_entry SET personal_content = NULL, anonymized_at = :at
             WHERE personal_content IS NOT NULL
               AND ((order_number IS NOT NULL AND order_number = ANY(:orderNumbers))
                 OR (customer_id IS NOT NULL AND customer_id = :customerId))
            """)
        .param("at", SqlTime.toSql(clock.instant()))
        .param("orderNumbers", orderNumbers.toArray(String[]::new))
        .param("customerId", customerId, java.sql.Types.VARCHAR)
        .update();
  }

  /**
   * 条件に当てはまる記録を、新しい順に返す。同じ日時なら、後から足したものを先にする（BR12.4）。
   *
   * @param offset 先頭から飛ばす件数。当てはまる数を超えていたら、最後のページを返す
   */
  public Page<OperationEntry> searchEntries(EntrySearch search, int offset, int limit) {
    var condition = conditionOf(search);
    var parameters = parametersOf(search);
    var total =
        jdbc.sql(
                "/* operationlog.countEntries */ SELECT count(*) FROM operation_entry WHERE "
                    + condition)
            .params(parameters)
            .query(Integer.class)
            .single();
    var lastOffset = Math.max(0, total - 1) / limit * limit;
    var found = Math.clamp(offset, 0, lastOffset);
    var entries =
        jdbc.sql(
                """
                /* operationlog.searchEntries */
                SELECT * FROM operation_entry WHERE %s
                ORDER BY occurred_at DESC, entry_id DESC
                LIMIT :limit OFFSET :offset
                """
                    .formatted(condition))
            .params(parameters)
            .param("limit", limit)
            .param("offset", found)
            .query((row, number) -> entryOf(row))
            .list();
    return new Page<>(entries, total, found, limit);
  }

  /** 選ばれた条件だけを並べる。索引で引けるようにするため。値は文に入れず、必ず引数で渡す。 */
  private static String conditionOf(EntrySearch search) {
    var conditions = new ArrayList<String>();
    conditions.add("occurred_at >= :from AND occurred_at < :until");
    if (search.staffId() != null) {
      conditions.add("staff_id = :staffId");
    }
    if (search.actorKind() != null) {
      conditions.add("actor_kind = :actorKind");
    }
    if (search.operationKind() != null) {
      conditions.add("operation_kind = :operationKind");
    }
    return String.join(" AND ", conditions);
  }

  private static Map<String, Object> parametersOf(EntrySearch search) {
    var parameters = new HashMap<String, Object>();
    parameters.put("from", startOf(search.from()));
    parameters.put("until", startOf(search.to().plusDays(1)));
    parameters.put("staffId", search.staffId());
    parameters.put("actorKind", search.actorKind() == null ? null : codeOf(search.actorKind()));
    parameters.put("operationKind", search.operationKind());
    return parameters;
  }

  /** その日の、日本時間の 0 時（NFR15.3）。 */
  private static OffsetDateTime startOf(LocalDate day) {
    return SqlTime.toSql(day.atStartOfDay(BusinessCalendar.ZONE).toInstant());
  }

  private static OperationEntry entryOf(ResultSet row) throws SQLException {
    return new OperationEntry(
        row.getString("entry_id"),
        SqlTime.required(row, "occurred_at"),
        Actor.Kind.valueOf(row.getString("actor_kind").toUpperCase(Locale.ROOT)),
        row.getString("staff_id"),
        row.getString("operation_kind"),
        row.getString("target_kind"),
        row.getString("target_id"),
        row.getString("order_number"),
        row.getString("customer_id"),
        row.getString("content"),
        row.getString("personal_content"),
        SqlTime.optional(row, "anonymized_at") != null);
  }

  private static String codeOf(Actor.Kind kind) {
    return kind.name().toLowerCase(Locale.ROOT);
  }
}
