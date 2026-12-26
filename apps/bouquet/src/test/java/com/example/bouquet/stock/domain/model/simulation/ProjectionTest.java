package com.example.bouquet.stock.domain.model.simulation;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ProjectionTest {

    private static LocalDate d(int day) {
        return LocalDate.of(2026, 6, day);
    }

    @Test
    void 最初の不足日は_不足の日のうち最も早い日() {
        Projection projection = new Projection(List.of(
                new DayProjection(d(1), 10, 0, 0, 0),
                new DayProjection(d(2), 0, 0, 12, 0),
                new DayProjection(d(3), 0, 0, 5, 0)), List.of(d(2), d(3)));

        assertThat(projection.firstShortageDate()).contains(d(2));
    }

    @Test
    void 不足の日が新しい順に並んでいても_最初の不足日は最も早い日() {
        Projection projection = new Projection(List.of(
                new DayProjection(d(2), 0, 0, 12, 0),
                new DayProjection(d(3), 0, 0, 5, 0)), List.of(d(3), d(2)));

        assertThat(projection.firstShortageDate()).contains(d(2));
    }

    @Test
    void 同じ日に不足と廃棄予定があっても_どちらも要約に数える() {
        Projection projection = new Projection(List.of(
                new DayProjection(d(1), 10, 0, 0, 0),
                new DayProjection(d(2), 0, 0, 6, 4)), List.of(d(2)));

        assertThat(projection.firstShortageDate()).contains(d(2));
        assertThat(projection.expiringTotal()).isEqualTo(4);
    }

    @Test
    void 不足がなければ_最初の不足日はない() {
        Projection projection = new Projection(List.of(new DayProjection(d(1), 10, 0, 0, 0)), List.of());

        assertThat(projection.firstShortageDate()).isEmpty();
    }

    @Test
    void 廃棄予定の合計は_期間のすべての日の廃棄予定の和() {
        Projection projection = new Projection(List.of(
                new DayProjection(d(1), 10, 0, 0, 0),
                new DayProjection(d(2), 4, 0, 6, 2),
                new DayProjection(d(3), 0, 0, 8, 6)), List.of());

        assertThat(projection.expiringTotal()).isEqualTo(8);
    }

    @Test
    void 廃棄予定がなければ_合計は0() {
        Projection projection = new Projection(List.of(new DayProjection(d(1), 10, 0, 0, 0)), List.of());

        assertThat(projection.expiringTotal()).isZero();
    }
}
