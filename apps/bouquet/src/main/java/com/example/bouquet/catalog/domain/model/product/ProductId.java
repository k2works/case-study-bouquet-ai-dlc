package com.example.bouquet.catalog.domain.model.product;

import org.jmolecules.ddd.annotation.ValueObject;

/**
 * 商品 ID
 */
@ValueObject
public record ProductId(long value) {
}
