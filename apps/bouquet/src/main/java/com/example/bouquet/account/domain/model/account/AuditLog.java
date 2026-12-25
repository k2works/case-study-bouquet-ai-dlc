package com.example.bouquet.account.domain.model.account;

import org.jmolecules.architecture.hexagonal.SecondaryPort;
import org.jmolecules.ddd.annotation.Repository;

import java.time.Instant;
import java.util.List;

/**
 * 認証の監査ログ
 *
 * <p>誰が・いつ・何をしたかを記録する。パスワード・OTP・リカバリコード、入力されたログイン ID は記録しない。
 */
@Repository
@SecondaryPort
public interface AuditLog {

    /** 事象を記録する。アカウントが特定できないとき（存在しないログイン ID）は、アカウント ID を null にする。 */
    void record(Long accountId, AuditEvent event, Instant at);

    /** 新しい順。 */
    List<Entry> recent(int limit);

    /** 監査ログの 1 件。 */
    record Entry(Long accountId, AuditEvent event, Instant at) {
    }
}
