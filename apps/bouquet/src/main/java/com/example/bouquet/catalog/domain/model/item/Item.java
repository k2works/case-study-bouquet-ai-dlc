package com.example.bouquet.catalog.domain.model.item;

import com.example.bouquet.catalog.domain.model.DomainViolation;
import com.example.bouquet.catalog.domain.model.supplier.SupplierId;
import org.jmolecules.ddd.annotation.AggregateRoot;

/**
 * 単品
 *
 * <p>集約ルート。仕入先は 1 つだけ持つ（BR-05）。登録前は ID を持たない（null）。
 */
@AggregateRoot
public record Item(
        ItemId id,
        ItemName name,
        ShelfLifeDays shelfLifeDays,
        PurchaseUnit purchaseUnit,
        LeadTimeDays leadTimeDays,
        SupplierId supplierId) {

    public Item {
        if (supplierId == null) {
            throw new DomainViolation("supplierId", "仕入先を選択してください");
        }
    }

    /**
     * 新しい単品を登録する（ID は採番前）。
     */
    public static Item register(String name, int shelfLifeDays, int purchaseUnit, int leadTimeDays,
            SupplierId supplierId) {
        return new Item(null, new ItemName(name), new ShelfLifeDays(shelfLifeDays),
                new PurchaseUnit(purchaseUnit), new LeadTimeDays(leadTimeDays), supplierId);
    }

    /**
     * 属性を更新した単品を返す（ID は変わらない。検査は登録と同じ）。
     *
     * <p>すでにあるロットの品質維持期限は、入荷の時点で確定しているため、更新で変わらない（ADR-0003）。
     */
    public Item update(String newName, int newShelfLifeDays, int newPurchaseUnit, int newLeadTimeDays,
            SupplierId newSupplierId) {
        return new Item(id, new ItemName(newName), new ShelfLifeDays(newShelfLifeDays),
                new PurchaseUnit(newPurchaseUnit), new LeadTimeDays(newLeadTimeDays), newSupplierId);
    }

    /**
     * 採番された ID を持つ単品にする。
     */
    public Item withId(ItemId newId) {
        return new Item(newId, name, shelfLifeDays, purchaseUnit, leadTimeDays, supplierId);
    }
}
