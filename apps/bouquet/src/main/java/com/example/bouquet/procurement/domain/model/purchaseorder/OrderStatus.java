package com.example.bouquet.procurement.domain.model.purchaseorder;

import org.jmolecules.ddd.annotation.ValueObject;

/** 発注の状態。発注済 → 入荷済のみ。 */
@ValueObject
public enum OrderStatus {
    ORDERED("発注済"),
    RECEIVED("入荷済");

    private final String label;

    OrderStatus(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
