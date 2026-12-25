package com.example.bouquet.procurement.domain.model.purchaseorder;

import org.jmolecules.ddd.annotation.Entity;

import java.time.LocalDate;

/**
 * 入荷
 *
 * <p>発注に対する入荷の実績。受取数量と、発注の数量との差異（受取 − 発注）を持つ。
 */
@Entity
public record Arrival(LocalDate arrivalDate, int quantity, int difference, String note) {
}
