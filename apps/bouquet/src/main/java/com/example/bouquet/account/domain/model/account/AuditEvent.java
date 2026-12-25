package com.example.bouquet.account.domain.model.account;

import org.jmolecules.ddd.annotation.ValueObject;

/** 認証の監査ログの事象（NFR-S-08）。 */
@ValueObject
public enum AuditEvent {
    ACCOUNT_REGISTERED("アカウントの登録"),
    PASSWORD_VERIFIED("パスワードの確認"),
    PASSWORD_FAILED("パスワードの失敗"),
    OTP_ENROLLED("OTP の登録"),
    OTP_VERIFIED("OTP の確認"),
    OTP_FAILED("OTP の失敗"),
    RECOVERY_CODE_USED("リカバリコードの使用"),
    RECOVERY_CODE_FAILED("リカバリコードの失敗"),
    ACCOUNT_LOCKED("ロック"),
    ACCOUNT_UNLOCKED("ロックの解除"),
    OTP_RESET("OTP のリセット"),
    LOGOUT("ログアウト");

    private final String label;

    AuditEvent(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
