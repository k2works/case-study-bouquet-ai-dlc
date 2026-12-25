package com.example.bouquet.catalog.domain.model.product;

import com.example.bouquet.catalog.domain.model.DomainViolation;

/**
 * 価格
 *
 * <p>円。0 以上の整数。税の扱いは範囲外。
 */
public record Price(int value) {

    public Price {
        if (value < 0) {
            throw new DomainViolation("price", "価格は 0 以上の整数にしてください");
        }
    }
}
