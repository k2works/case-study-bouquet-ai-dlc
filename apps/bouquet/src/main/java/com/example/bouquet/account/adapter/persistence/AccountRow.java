package com.example.bouquet.account.adapter.persistence;

import java.time.LocalDateTime;

/** acc_account の行 */
public class AccountRow {
    private Long accountId;
    private String loginId;
    private String passwordHash;
    private String role;
    private String otpSecretEncrypted;
    private boolean otpEnabled;
    private long lastOtpStep;
    private int failedCount;
    private LocalDateTime lockedUntil;
    private long version;

    public Long getAccountId() { return accountId; }
    public void setAccountId(Long accountId) { this.accountId = accountId; }
    public String getLoginId() { return loginId; }
    public void setLoginId(String loginId) { this.loginId = loginId; }
    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }
    public String getOtpSecretEncrypted() { return otpSecretEncrypted; }
    public void setOtpSecretEncrypted(String otpSecretEncrypted) { this.otpSecretEncrypted = otpSecretEncrypted; }
    public boolean isOtpEnabled() { return otpEnabled; }
    public void setOtpEnabled(boolean otpEnabled) { this.otpEnabled = otpEnabled; }
    public long getLastOtpStep() { return lastOtpStep; }
    public void setLastOtpStep(long lastOtpStep) { this.lastOtpStep = lastOtpStep; }
    public int getFailedCount() { return failedCount; }
    public void setFailedCount(int failedCount) { this.failedCount = failedCount; }
    public LocalDateTime getLockedUntil() { return lockedUntil; }
    public void setLockedUntil(LocalDateTime lockedUntil) { this.lockedUntil = lockedUntil; }
    public long getVersion() { return version; }
    public void setVersion(long version) { this.version = version; }
}
