package com.example.bouquet.catalog.domain.model.item;

import org.jmolecules.ddd.annotation.ValueObject;

/**
 * 単品 ID
 */
@ValueObject
public record ItemId(long value) {
}
