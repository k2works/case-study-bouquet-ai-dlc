package com.example.bouquet.stock.application;

import com.example.bouquet.catalog.application.CatalogService;
import com.example.bouquet.stock.application.StockService.Outcome;
import com.example.bouquet.stock.application.StockService.ReservationLine;
import com.example.bouquet.stock.domain.model.itemstock.ItemStockId;
import com.example.bouquet.stock.domain.model.itemstock.ItemStockRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 並行の確保のシナリオ。H2 と PostgreSQL の両方で、同じシナリオを実行して差を比べる。
 * 各テストはコミットされた実データで動くので、単品は実行ごとに別の名前で作る。今日は 2026-06-01。
 */
abstract class ConcurrentReservationScenarios {

    static final int THREADS = 16;

    @MockitoBean
    Clock clock;
    @Autowired
    StockService stock;
    @Autowired
    CatalogService catalog;
    @Autowired
    ItemStockRepository stocks;

    private final AtomicLong orderIds = new AtomicLong(1_000);
    private long supplierId;
    private String suffix;

    static LocalDate d(int day) {
        return LocalDate.of(2026, 6, day);
    }

    @BeforeEach
    void setUp() {
        org.mockito.Mockito.when(clock.instant()).thenReturn(Instant.parse("2026-06-01T00:00:00Z"));
        org.mockito.Mockito.when(clock.getZone()).thenReturn(ZoneId.of("UTC"));
        suffix = Long.toString(System.nanoTime());
        supplierId = catalog.registerSupplier("並行試験の仕入先" + suffix, null).id().value();
    }

    private long newItem(String name, int stockQuantity) {
        long itemId = catalog.registerItem(name + suffix, 5, 10, 2, supplierId).id().value();
        if (stockQuantity > 0) {
            stock.receive(itemId, itemId, d(1), stockQuantity);
        }
        return itemId;
    }

    private <T> List<T> runConcurrently(List<Callable<T>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        CountDownLatch ready = new CountDownLatch(tasks.size());
        CountDownLatch start = new CountDownLatch(1);
        List<Future<T>> futures = new ArrayList<>();
        for (Callable<T> task : tasks) {
            futures.add(pool.submit(() -> {
                ready.countDown();
                start.await();
                return task.call();
            }));
        }
        ready.await();
        start.countDown();
        List<T> results = new ArrayList<>();
        for (Future<T> future : futures) {
            results.add(future.get(60, TimeUnit.SECONDS));
        }
        pool.shutdown();
        return results;
    }

    @Test
    @Timeout(90)
    void 同じ単品への同時の確保で_合計が在庫を超えない() throws Exception {
        long item = newItem("バラ", 10);
        List<Callable<Outcome>> tasks = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            long orderId = orderIds.incrementAndGet();
            tasks.add(() -> stock.reserve(orderId, d(2), List.of(new ReservationLine(item, 1))));
        }

        List<Outcome> outcomes = runConcurrently(tasks);

        long accepted = outcomes.stream().filter(o -> o instanceof Outcome.Accepted).count();
        assertThat(accepted).isEqualTo(10);
        int reserved = stocks.load(new ItemStockId(item)).reservations().stream().mapToInt(r -> r.quantity()).sum();
        assertThat(reserved).isEqualTo(10);
    }

    @Test
    @Timeout(90)
    void 複数の単品を逆の順に同時に確保しても_デッドロックしない() throws Exception {
        long a = newItem("カスミ草", 100);
        long b = newItem("ガーベラ", 100);
        List<Callable<Outcome>> tasks = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            long orderId = orderIds.incrementAndGet();
            List<ReservationLine> lines = i % 2 == 0
                    ? List.of(new ReservationLine(a, 1), new ReservationLine(b, 1))
                    : List.of(new ReservationLine(b, 1), new ReservationLine(a, 1));
            tasks.add(() -> stock.reserve(orderId, d(2), lines));
        }

        List<Outcome> outcomes = runConcurrently(tasks);

        assertThat(outcomes).allMatch(o -> o instanceof Outcome.Accepted);
        assertThat(stocks.load(new ItemStockId(a)).reservations()).hasSize(THREADS);
        assertThat(stocks.load(new ItemStockId(b)).reservations()).hasSize(THREADS);
    }

    @Test
    @Timeout(90)
    void 複数の単品の確保は_足りない単品があれば全部取り消される() throws Exception {
        long plenty = newItem("十分な単品", 100);
        long scarce = newItem("少ない単品", 3);
        List<Callable<Outcome>> tasks = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            long orderId = orderIds.incrementAndGet();
            tasks.add(() -> stock.reserve(orderId, d(2),
                    List.of(new ReservationLine(plenty, 1), new ReservationLine(scarce, 1))));
        }

        List<Outcome> outcomes = runConcurrently(tasks);

        long accepted = outcomes.stream().filter(o -> o instanceof Outcome.Accepted).count();
        assertThat(accepted).isEqualTo(3);
        assertThat(stocks.load(new ItemStockId(scarce)).reservations()).hasSize(3);
        assertThat(stocks.load(new ItemStockId(plenty)).reservations()).hasSize(3);
    }

    @Test
    @Timeout(90)
    void 初めての単品に同時に確保しても_行の作成で衝突しない() throws Exception {
        long item = catalog.registerItem("新しい単品" + suffix, 5, 10, 2, supplierId).id().value();
        List<Callable<Outcome>> tasks = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            long orderId = orderIds.incrementAndGet();
            tasks.add(() -> stock.reserve(orderId, d(2), List.of(new ReservationLine(item, 1))));
        }

        List<Outcome> outcomes = runConcurrently(tasks);

        assertThat(outcomes).allMatch(o -> o instanceof Outcome.Rejected);
    }
}
