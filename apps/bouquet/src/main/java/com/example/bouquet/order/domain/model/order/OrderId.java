package com.example.bouquet.order.domain.model.order;

import org.jmolecules.ddd.annotation.ValueObject;

/** 受注 ID */
@ValueObject
public record OrderId(long value) {
}
