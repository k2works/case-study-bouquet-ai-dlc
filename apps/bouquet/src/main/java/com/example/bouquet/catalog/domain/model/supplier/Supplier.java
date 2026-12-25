package com.example.bouquet.catalog.domain.model.supplier;

import org.jmolecules.ddd.annotation.AggregateRoot;

/**
 * 仕入先
 *
 * <p>集約ルート。連絡先は任意で、形式は定めない。登録前は ID を持たない（null）。
 */
@AggregateRoot
public record Supplier(SupplierId id, SupplierName name, String contact) {

    /**
     * 新しい仕入先を登録する（ID は採番前）。
     */
    public static Supplier register(String name, String contact) {
        return new Supplier(null, new SupplierName(name), contact);
    }

    /**
     * 採番された ID を持つ仕入先にする。
     */
    public Supplier withId(SupplierId newId) {
        return new Supplier(newId, name, contact);
    }
}
