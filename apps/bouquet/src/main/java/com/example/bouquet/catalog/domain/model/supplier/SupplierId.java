package com.example.bouquet.catalog.domain.model.supplier;

import org.jmolecules.ddd.annotation.ValueObject;

/**
 * 仕入先 ID
 */
@ValueObject
public record SupplierId(long value) {
}
