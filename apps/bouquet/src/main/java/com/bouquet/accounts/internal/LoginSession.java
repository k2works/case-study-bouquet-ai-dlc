package com.bouquet.accounts.internal;

import com.bouquet.shared.OperatorKind;
import java.time.OffsetDateTime;

/**
 * ログインの状態です。
 *
 * @param sessionId ログインの番号を SHA-256 で変えた値。元の番号は保存しない（NFR4.4）
 * @param accountId 得意先またはスタッフの番号
 * @param lastActivityAt U1 では、ログインした日時
 */
record LoginSession(
    String sessionId, OperatorKind accountKind, long accountId, OffsetDateTime lastActivityAt) {}
