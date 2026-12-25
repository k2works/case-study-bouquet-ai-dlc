package com.example.bouquet.stock.domain.model.simulation;

import org.jmolecules.ddd.annotation.ValueObject;

import java.time.LocalDate;
import java.util.List;

/**
 * 在庫推移
 *
 * <p>日別の在庫推移と、確保に足りない日（不足の日）。不足の日がなければ、計画は成り立つ。
 */
@ValueObject
public record Projection(List<DayProjection> days, List<LocalDate> shortageDates) {

    public Projection {
        days = List.copyOf(days);
        shortageDates = List.copyOf(shortageDates);
    }

    public boolean holds() {
        return shortageDates.isEmpty();
    }

    public DayProjection day(LocalDate date) {
        return days.stream().filter(d -> d.date().equals(date)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("期間外の日です: " + date));
    }
}
