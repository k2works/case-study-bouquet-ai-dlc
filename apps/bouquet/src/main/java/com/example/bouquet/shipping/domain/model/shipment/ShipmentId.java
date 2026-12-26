package com.example.bouquet.shipping.domain.model.shipment;

import org.jmolecules.ddd.annotation.ValueObject;

/** 出荷 ID */
@ValueObject
public record ShipmentId(long value) {
}
