package com.example.bouquet.stock.application;

import com.example.bouquet.catalog.application.CatalogService;
import com.example.bouquet.stock.application.StockService.Outcome;
import com.example.bouquet.stock.application.StockService.ReservationLine;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 性能の確認（NFR-P-03）。30 日・単品あたり数十ロット・数百の確保で、在庫推移と確保の判定の時間を測る。
 * 基準は p95 で 2 秒以内。DB を含む実経路（H2）で測る。
 */
@Tag("performance")
@SpringBootTest
@Transactional
class StockPerformanceTest {

    private static final int LOTS = 40;
    private static final int RESERVATIONS = 400;
    private static final int RUNS = 30;
    private static final long LIMIT_MILLIS = 2_000;

    @MockitoBean
    Clock clock;
    @Autowired
    StockService stock;
    @Autowired
    CatalogService catalog;

    private static LocalDate d(int day) {
        return LocalDate.of(2026, 6, 1).plusDays(day - 1);
    }

    private long p95(List<Long> millis) {
        List<Long> sorted = new ArrayList<>(millis);
        Collections.sort(sorted);
        return sorted.get((int) Math.ceil(sorted.size() * 0.95) - 1);
    }

    @Test
    void 在庫推移と確保の判定は_三十日_四十ロット_四百の確保でも二秒以内() {
        org.mockito.Mockito.when(clock.instant()).thenReturn(Instant.parse("2026-06-01T00:00:00Z"));
        org.mockito.Mockito.when(clock.getZone()).thenReturn(ZoneId.of("UTC"));
        long supplier = catalog.registerSupplier("性能試験の仕入先", null).id().value();
        long item = catalog.registerItem("性能試験のバラ", 30, 10, 2, supplier).id().value();
        for (int i = 0; i < LOTS; i++) {
            stock.receive(10_000L + i, item, d(1 + i % 5), 100);
        }
        for (int i = 0; i < RESERVATIONS; i++) {
            Outcome outcome = stock.reserve(i + 1L, d(2 + i % 29), List.of(new ReservationLine(item, 1)));
            assertThat(outcome).isInstanceOf(Outcome.Accepted.class);
        }

        List<Long> projectionMillis = new ArrayList<>();
        List<Long> reserveMillis = new ArrayList<>();
        for (int run = 0; run < RUNS; run++) {
            long t0 = System.nanoTime();
            var projection = stock.projection(item, d(1), d(30));
            projectionMillis.add((System.nanoTime() - t0) / 1_000_000);
            assertThat(projection.days()).hasSize(30);

            long t1 = System.nanoTime();
            stock.reserve(100_000L + run, d(20), List.of(new ReservationLine(item, 1)));
            reserveMillis.add((System.nanoTime() - t1) / 1_000_000);
        }

        System.out.printf("NFR-P-03: 在庫推移 p95=%d ms（最大 %d ms）、確保の判定 p95=%d ms（最大 %d ms）%n",
                p95(projectionMillis), Collections.max(projectionMillis), p95(reserveMillis),
                Collections.max(reserveMillis));
        assertThat(p95(projectionMillis)).isLessThanOrEqualTo(LIMIT_MILLIS);
        assertThat(p95(reserveMillis)).isLessThanOrEqualTo(LIMIT_MILLIS);
    }
}
