package com.example.bouquet.procurement.domain.model.purchaseorder;

import org.jmolecules.ddd.annotation.ValueObject;

/**
 * 発注の条件
 *
 * <p>発注の時点の、単品の購入単位・リードタイム・仕入先。unit-catalog の型は使わず、値だけで受け取る。
 */
@ValueObject
public record OrderTerms(int purchaseUnit, int leadTimeDays, long supplierId) {
}
