package com.example.bouquet.stock.domain.model.simulation;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class StockSimulationTest {

    private static final LocalDate D1 = LocalDate.of(2026, 6, 1);

    private static LocalDate d(int day) {
        return LocalDate.of(2026, 6, day);
    }

    private final StockSimulation simulation = new StockSimulation();

    @Test
    void 在庫に入荷予定を加え出庫予定と廃棄予定を引いた値が日別に求まる() {
        // 入荷日 06-01・期限 06-04 に 10。入荷予定 06-03 に 10（期限 06-06）。06-02 に確保 6
        Projection projection = simulation.simulate(
                List.of(new LotSnapshot(d(1), d(4), 10, false), new LotSnapshot(d(3), d(6), 10, true)),
                List.of(new ReservationSnapshot(d(2), 6)),
                d(1), d(6));

        assertThat(projection.days()).extracting(DayProjection::projectedQuantity)
                .containsExactly(10, 4, 14, 14, 10, 10);
        assertThat(projection.days()).extracting(DayProjection::arrivalQuantity)
                .containsExactly(0, 0, 10, 0, 0, 0);
        assertThat(projection.days()).extracting(DayProjection::reservedQuantity)
                .containsExactly(0, 6, 0, 0, 0, 0);
        assertThat(projection.days()).extracting(DayProjection::expiringQuantity)
                .containsExactly(0, 0, 0, 0, 4, 0);
        assertThat(projection.holds()).isTrue();
    }

    @Test
    void 例9_廃棄予定は期限を過ぎて残る数量で確保した分を含まない() {
        Projection projection = simulation.simulate(
                List.of(new LotSnapshot(d(1), d(4), 10, false)),
                List.of(new ReservationSnapshot(d(2), 4)),
                d(1), d(6));

        assertThat(projection.day(d(5)).expiringQuantity()).isEqualTo(6);
    }

    @Test
    void 期限の日まで使え翌日から使えない() {
        Projection projection = simulation.simulate(
                List.of(new LotSnapshot(d(1), d(4), 10, false)), List.of(), d(1), d(6));

        assertThat(projection.day(d(4)).projectedQuantity()).isEqualTo(10);
        assertThat(projection.day(d(5)).projectedQuantity()).isZero();
        assertThat(projection.day(d(5)).expiringQuantity()).isEqualTo(10);
    }

    @Test
    void 使えるロットの合計が確保に足りない日は不足の日になる() {
        Projection projection = simulation.simulate(
                List.of(new LotSnapshot(d(1), d(4), 10, false)),
                List.of(new ReservationSnapshot(d(2), 11), new ReservationSnapshot(d(5), 1)),
                d(1), d(6));

        assertThat(projection.shortageDates()).containsExactly(d(2), d(5));
        assertThat(projection.holds()).isFalse();
    }

    @Test
    void 期限の近いロットから先に消費する() {
        // 06-01 に 10（期限 06-04）と 06-02 に 5（期限 06-05）。06-02 に 10 を確保すると、期限の近いロットを使い切る
        Projection projection = simulation.simulate(
                List.of(new LotSnapshot(d(2), d(5), 5, false), new LotSnapshot(d(1), d(4), 10, false)),
                List.of(new ReservationSnapshot(d(2), 10), new ReservationSnapshot(d(5), 5)),
                d(1), d(6));

        assertThat(projection.holds()).isTrue();
    }

    @Test
    void 同じ期限のロットは並びの順に消費する() {
        Projection projection = simulation.simulate(
                List.of(new LotSnapshot(d(1), d(4), 3, false), new LotSnapshot(d(1), d(4), 3, false)),
                List.of(new ReservationSnapshot(d(2), 4)),
                d(1), d(5));

        assertThat(projection.day(d(2)).projectedQuantity()).isEqualTo(2);
    }

    @Test
    void 開始日より前の出荷日の確保は開始日の確保として数える() {
        Projection projection = simulation.simulate(
                List.of(new LotSnapshot(d(1), d(4), 10, false)),
                List.of(new ReservationSnapshot(LocalDate.of(2026, 5, 30), 4)),
                D1, d(3));

        assertThat(projection.day(D1).reservedQuantity()).isEqualTo(4);
        assertThat(projection.day(D1).projectedQuantity()).isEqualTo(6);
    }

    @Test
    void 在庫も確保もなければ全日が0になる() {
        Projection projection = simulation.simulate(List.of(), List.of(), d(1), d(3));

        assertThat(projection.days()).hasSize(3);
        assertThat(projection.days()).allSatisfy(day -> assertThat(day.projectedQuantity()).isZero());
        assertThat(projection.holds()).isTrue();
    }
}
