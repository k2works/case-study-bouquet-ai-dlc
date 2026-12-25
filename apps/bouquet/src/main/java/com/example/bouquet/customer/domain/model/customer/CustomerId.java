package com.example.bouquet.customer.domain.model.customer;

import org.jmolecules.ddd.annotation.ValueObject;

/** 得意先 ID */
@ValueObject
public record CustomerId(long value) {
}
