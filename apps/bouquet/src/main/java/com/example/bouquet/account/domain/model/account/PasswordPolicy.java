package com.example.bouquet.account.domain.model.account;

import com.example.bouquet.account.domain.model.DomainViolation;
import org.jmolecules.ddd.annotation.ValueObject;

/** パスワードの方針。12 文字以上で、同じ文字だけでなく、ログイン ID と同じでない。 */
@ValueObject
final class PasswordPolicy {

    static final int MIN_LENGTH = 12;

    private PasswordPolicy() {
    }

    static void check(String raw, LoginId loginId) {
        if (raw == null || raw.length() < MIN_LENGTH) {
            throw new DomainViolation("password", "パスワードは " + MIN_LENGTH + " 文字以上で入力してください");
        }
        if (raw.chars().distinct().count() < 2) {
            throw new DomainViolation("password", "同じ文字だけのパスワードは使えません");
        }
        if (raw.equalsIgnoreCase(loginId.value())) {
            throw new DomainViolation("password", "ログイン ID と同じパスワードは使えません");
        }
    }
}
