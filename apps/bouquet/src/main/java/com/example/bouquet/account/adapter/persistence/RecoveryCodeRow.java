package com.example.bouquet.account.adapter.persistence;

import java.time.LocalDateTime;

/** acc_recovery_code の行 */
public class RecoveryCodeRow {
    private String codeHash;
    private LocalDateTime usedAt;

    public String getCodeHash() { return codeHash; }
    public void setCodeHash(String codeHash) { this.codeHash = codeHash; }
    public LocalDateTime getUsedAt() { return usedAt; }
    public void setUsedAt(LocalDateTime usedAt) { this.usedAt = usedAt; }
}
