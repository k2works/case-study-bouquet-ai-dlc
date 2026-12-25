package com.example.bouquet.catalog.domain.model.product;

import com.example.bouquet.catalog.domain.model.DomainViolation;
import com.example.bouquet.catalog.domain.model.item.ItemId;
import org.jmolecules.ddd.annotation.ValueObject;

/**
 * 商品構成の行
 *
 * <p>値オブジェクト。単品 ID と、1 以上の整数の数量。
 */
@ValueObject
public record CompositionLine(ItemId itemId, int quantity) {

    public CompositionLine {
        if (itemId == null) {
            throw new DomainViolation("itemId", "単品を選択してください");
        }
        if (quantity < 1) {
            throw new DomainViolation("quantity", "数量は 1 以上の整数にしてください");
        }
    }
}
