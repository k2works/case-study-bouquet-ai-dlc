package com.bouquet.ordering.internal;

import com.bouquet.shared.OperatorKind;
import java.time.OffsetDateTime;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** 確定用の番号の発行の記録の読み書きです。 */
@Repository
class OrderSubmissionStore {

  private final JdbcClient jdbc;

  OrderSubmissionStore(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  void add(OrderSubmission submission) {
    jdbc.sql(
            """
            insert into ordering.order_submission
              (submission_key, operator_kind, operator_id, issued_at)
            values (?, ?, ?, ?)
            """)
        .param(submission.submissionKey())
        .param(submission.operatorKind().name())
        .param(submission.operatorId())
        .param(submission.issuedAt())
        .update();
  }

  /** 指定の日時より前に発行した記録を消します。受注は変えません（BR18.4）。 */
  int purgeIssuedBefore(OffsetDateTime cutoff) {
    return jdbc.sql("delete from ordering.order_submission where issued_at < ?")
        .param(cutoff)
        .update();
  }

  Optional<OrderSubmission> find(String submissionKey) {
    return jdbc.sql(
            """
            select submission_key, operator_kind, operator_id, issued_at
            from ordering.order_submission where submission_key = ?
            """)
        .param(submissionKey)
        .query((row, rowNumber) ->
            new OrderSubmission(
                row.getString("submission_key"),
                OperatorKind.valueOf(row.getString("operator_kind")),
                row.getLong("operator_id"),
                row.getObject("issued_at", OffsetDateTime.class)))
        .optional();
  }
}
