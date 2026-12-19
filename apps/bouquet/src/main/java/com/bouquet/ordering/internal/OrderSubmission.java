package com.bouquet.ordering.internal;

import com.bouquet.shared.OperatorKind;
import java.time.OffsetDateTime;

/**
 * 確定用の番号を、誰に発行したかの記録です（BR4.3）。
 *
 * @param operatorId 得意先またはスタッフの番号
 */
record OrderSubmission(
    String submissionKey, OperatorKind operatorKind, long operatorId, OffsetDateTime issuedAt) {}
