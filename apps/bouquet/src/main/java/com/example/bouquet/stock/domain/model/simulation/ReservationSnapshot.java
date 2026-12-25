package com.example.bouquet.stock.domain.model.simulation;

import org.jmolecules.ddd.annotation.ValueObject;

import java.time.LocalDate;

/**
 * 確保の断面
 *
 * <p>シミュレーションの入力。出荷日と数量。
 */
@ValueObject
public record ReservationSnapshot(LocalDate shipDate, int quantity) {
}
