package com.example.bouquet.datechange.domain.model.request;

import org.jmolecules.ddd.annotation.ValueObject;

/** 届け日変更の申込 ID */
@ValueObject
public record DateChangeRequestId(long value) {
}
