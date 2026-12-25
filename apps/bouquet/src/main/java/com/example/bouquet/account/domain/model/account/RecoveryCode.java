package com.example.bouquet.account.domain.model.account;

import org.jmolecules.ddd.annotation.ValueObject;

import java.time.Instant;

/** リカバリコード。ハッシュだけを持つ。使うと使用日時が入り、再び使えない。 */
@ValueObject
public record RecoveryCode(String hash, Instant usedAt) {

    public boolean isUsed() {
        return usedAt != null;
    }

    @Override
    public String toString() {
        return "RecoveryCode[****]";
    }
}
