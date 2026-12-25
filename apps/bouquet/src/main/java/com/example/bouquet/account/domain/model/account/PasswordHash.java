package com.example.bouquet.account.domain.model.account;

import org.jmolecules.ddd.annotation.ValueObject;

/** パスワードのハッシュ。生のパスワードは持たない。 */
@ValueObject
public record PasswordHash(String value) {

    @Override
    public String toString() {
        return "PasswordHash[****]";
    }
}
