package com.example.bouquet.account.adapter.persistence;

import java.time.LocalDateTime;

/** acc_audit_log の行 */
public class AuditLogRow {
    private Long accountId;
    private String event;
    private LocalDateTime occurredAt;

    public Long getAccountId() { return accountId; }
    public void setAccountId(Long accountId) { this.accountId = accountId; }
    public String getEvent() { return event; }
    public void setEvent(String event) { this.event = event; }
    public LocalDateTime getOccurredAt() { return occurredAt; }
    public void setOccurredAt(LocalDateTime occurredAt) { this.occurredAt = occurredAt; }
}
