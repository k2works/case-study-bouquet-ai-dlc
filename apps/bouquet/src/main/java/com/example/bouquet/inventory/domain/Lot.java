package com.example.bouquet.inventory.domain;

import java.time.LocalDate;

/**
 * 入荷分。同じ日に入荷した花材の、残りの本数。
 *
 * @param arrivedOn 入荷日
 * @param quantity 残りの本数
 */
public record Lot(LocalDate arrivedOn, int quantity) {}
