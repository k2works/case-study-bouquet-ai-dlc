package com.example.bouquet.catalog.domain.model.item;

import com.example.bouquet.catalog.domain.model.DomainViolation;

/**
 * 品質維持日数
 *
 * <p>品質維持日数。入荷日から数えた、品質を保てる日数。1 以上の整数。
 */
public record ShelfLifeDays(int value) {

    public ShelfLifeDays {
        if (value < 1) {
            throw new DomainViolation("shelfLifeDays", "品質維持日数 は 1 以上の整数にしてください");
        }
    }
}
