package com.example.bouquet.account.domain.model.account;

import org.jmolecules.ddd.annotation.ValueObject;

/** アカウント ID */
@ValueObject
public record AccountId(long value) {
}
