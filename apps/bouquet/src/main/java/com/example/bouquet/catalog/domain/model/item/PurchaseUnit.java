package com.example.bouquet.catalog.domain.model.item;

import com.example.bouquet.catalog.domain.model.DomainViolation;
import org.jmolecules.ddd.annotation.ValueObject;

/**
 * 購入単位
 *
 * <p>購入単位。仕入先から買える数量の単位。1 以上の整数。
 */
@ValueObject
public record PurchaseUnit(int value) {

    public PurchaseUnit {
        if (value < 1) {
            throw new DomainViolation("purchaseUnit", "購入単位は 1 以上の整数にしてください");
        }
    }
}
