package com.example.bouquet.inventory.domain;

import java.time.LocalDate;

/**
 * 入荷予定の行。1 回の入荷の、日と本数。
 *
 * @param arrivalId 予定の番号
 * @param expectedOn 入荷する日
 * @param quantity 本数
 */
public record PlannedArrival(String arrivalId, LocalDate expectedOn, int quantity) {}
