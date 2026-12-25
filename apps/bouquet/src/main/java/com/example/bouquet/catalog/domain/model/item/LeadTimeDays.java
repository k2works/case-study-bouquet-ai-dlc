package com.example.bouquet.catalog.domain.model.item;

import com.example.bouquet.catalog.domain.model.DomainViolation;

/**
 * リードタイム
 *
 * <p>リードタイム。発注から入荷までにかかる日数。1 以上の整数。
 */
public record LeadTimeDays(int value) {

    public LeadTimeDays {
        if (value < 1) {
            throw new DomainViolation("leadTimeDays", "リードタイム は 1 以上の整数にしてください");
        }
    }
}
