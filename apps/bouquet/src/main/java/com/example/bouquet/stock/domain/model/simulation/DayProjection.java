package com.example.bouquet.stock.domain.model.simulation;

import org.jmolecules.ddd.annotation.ValueObject;

import java.time.LocalDate;

/**
 * 日別の在庫推移
 *
 * <p>在庫予定数は、その日の確保を消費したあとに、使えるロットに残る数量。廃棄予定は、前日に期限を迎えて残った数量。
 */
@ValueObject
public record DayProjection(LocalDate date, int projectedQuantity, int arrivalQuantity, int reservedQuantity,
                            int expiringQuantity) {
}
