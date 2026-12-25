package com.example.bouquet.catalog.domain.model.item;

import com.example.bouquet.catalog.domain.model.DomainViolation;
import org.jmolecules.ddd.annotation.ValueObject;

/**
 * リードタイム
 *
 * <p>リードタイム。発注から入荷までにかかる日数。1 以上の整数。
 */
@ValueObject
public record LeadTimeDays(int value) {

    public LeadTimeDays {
        if (value < 1) {
            throw new DomainViolation("leadTimeDays", "リードタイムは 1 以上の整数にしてください");
        }
    }
}
