package com.example.bouquet.order.domain.model.order;

import org.jmolecules.ddd.annotation.ValueObject;

/** 受注の状態。受注済 → 出荷済のみ。 */
@ValueObject
public enum OrderStatus {
    ORDERED("受注済"),
    SHIPPED("出荷済");

    private final String label;

    OrderStatus(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
