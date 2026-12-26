package com.example.bouquet.stock.domain.model.simulation;

import org.jmolecules.ddd.annotation.ValueObject;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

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

    /** 最初の不足日。不足の日がなければ空。 */
    public Optional<LocalDate> firstShortageDate() {
        return shortageDates.stream().min(Comparator.naturalOrder());
    }

    /** 期間の廃棄予定の合計（本数）。 */
    public int expiringTotal() {
        return days.stream().mapToInt(DayProjection::expiringQuantity).sum();
    }

    public DayProjection day(LocalDate date) {
        return days.stream().filter(d -> d.date().equals(date)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("期間外の日です: " + date));
    }
}
