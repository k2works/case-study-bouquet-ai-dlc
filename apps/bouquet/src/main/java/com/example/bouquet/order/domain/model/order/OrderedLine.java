package com.example.bouquet.order.domain.model.order;

import com.example.bouquet.order.domain.model.DomainViolation;
import org.jmolecules.ddd.annotation.ValueObject;

/** 受注時の構成の行（単品と数量）。商品の構成を更新しても、受注の構成は変わらない（受注時の複写）。 */
@ValueObject
public record OrderedLine(long itemId, int quantity) {

    public OrderedLine {
        if (quantity < 1) {
            throw new DomainViolation("quantity", "数量は 1 以上にしてください");
        }
    }
}
