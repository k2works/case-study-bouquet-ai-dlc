package com.example.bouquet.account.adapter.persistence;

import com.example.bouquet.account.domain.model.account.AuditEvent;
import com.example.bouquet.account.domain.model.account.AuditLog;
import org.jmolecules.architecture.hexagonal.SecondaryAdapter;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

/** 認証の監査ログの MyBatis 実装 */
@Repository
@SecondaryAdapter
public class MyBatisAuditLog implements AuditLog {

    private final AccountMapper mapper;

    MyBatisAuditLog(AccountMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public void record(Long accountId, AuditEvent event, Instant at) {
        AuditLogRow row = new AuditLogRow();
        row.setAccountId(accountId);
        row.setEvent(event.name());
        row.setOccurredAt(MyBatisAccountRepository.toLocal(at));
        mapper.insertAudit(row);
    }

    @Override
    public List<Entry> recent(int limit) {
        return mapper.selectRecentAudit(limit).stream()
                .map(r -> new Entry(r.getAccountId(), AuditEvent.valueOf(r.getEvent()),
                        MyBatisAccountRepository.toInstant(r.getOccurredAt())))
                .toList();
    }
}
