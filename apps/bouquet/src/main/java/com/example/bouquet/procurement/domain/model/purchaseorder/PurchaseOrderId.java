package com.example.bouquet.procurement.domain.model.purchaseorder;

import org.jmolecules.ddd.annotation.ValueObject;

/** 発注 ID */
@ValueObject
public record PurchaseOrderId(long value) {
}
