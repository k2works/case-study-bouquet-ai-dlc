package com.example.bouquet.catalog.domain.model.product;

import com.example.bouquet.catalog.domain.model.DomainViolation;
import org.jmolecules.ddd.annotation.ValueObject;

/**
 * 価格
 *
 * <p>円。0 以上の整数。税の扱いは範囲外。
 */
@ValueObject
public record Price(int value) {

    public Price {
        if (value < 0) {
            throw new DomainViolation("price", "価格は 0 以上の整数にしてください");
        }
    }
}
