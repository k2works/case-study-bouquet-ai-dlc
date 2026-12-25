package com.example.bouquet.stock.domain.model.simulation;

import org.jmolecules.ddd.annotation.ValueObject;

import java.time.LocalDate;

/**
 * ロットの断面
 *
 * <p>シミュレーションの入力。入荷日（入荷予定は入荷予定日）から期限の日まで使える。
 *
 * @param expected 入荷予定なら true
 */
@ValueObject
public record LotSnapshot(LocalDate availableFrom, LocalDate expiryDate, int quantity, boolean expected) {
}
