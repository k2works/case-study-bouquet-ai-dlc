package com.example.bouquet.order.application;

import com.example.bouquet.catalog.application.CatalogService;
import com.example.bouquet.catalog.domain.model.item.ItemId;
import com.example.bouquet.catalog.domain.model.product.CompositionLine;
import com.example.bouquet.order.application.OrderService.PlaceCommand;
import com.example.bouquet.order.application.OrderService.PlaceResult;
import com.example.bouquet.stock.application.StockService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 並行の注文のシナリオ。H2 と PostgreSQL の両方で、同じシナリオを実行して差を比べる。
 * 各テストはコミットされた実データで動くので、単品・商品は実行ごとに別の名前で作る。今日は 2026-06-01 の 10:00（締め前）。出荷日は届け日の前日。
 */
abstract class ConcurrentOrderScenarios {

    private static final int THREADS = 12;
    private static final LocalDate DELIVERY = LocalDate.of(2026, 6, 10);

    @MockitoBean
    Clock clock;
    @Autowired
    OrderService orders;
    @Autowired
    CatalogService catalog;
    @Autowired
    StockService stock;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    com.example.bouquet.customer.application.CustomerService customers;

    private long productId;
    private long itemId;
    private long customerId;

    @BeforeEach
    void setUp() {
        org.mockito.Mockito.when(clock.instant()).thenReturn(Instant.parse("2026-06-01T01:00:00Z"));
        org.mockito.Mockito.when(clock.getZone()).thenReturn(ZoneId.of("UTC"));
    }

    private void prepare(int stockQuantity) {
        String suffix = Long.toString(System.nanoTime());
        long supplierId = catalog.registerSupplier("並行注文の仕入先" + suffix, null).id().value();
        itemId = catalog.registerItem("並行注文の単品" + suffix, 14, 10, 2, supplierId).id().value();
        stock.receive(itemId, itemId, LocalDate.of(2026, 6, 1), stockQuantity);
        customerId = customers.registerPhoneCustomer("並行注文の得意先", "090-0000-" + suffix.substring(suffix.length() - 4));
        productId = catalog.registerProduct("並行注文の商品" + suffix, 3000,
                List.of(new CompositionLine(new ItemId(itemId), 1))).id().value();
    }

    @AfterEach
    void cleanUp() {
        // 固定名の H2 は JVM 内で共有される。コミットしたデータは、他のテストの件数の検証を狂わせるため消す
        jdbc.update("DELETE FROM stk_reservation WHERE item_id = ?", itemId);
        jdbc.update("DELETE FROM ord_order_line WHERE order_id IN (SELECT order_id FROM ord_order WHERE product_id = ?)",
                productId);
        jdbc.update("DELETE FROM ord_order WHERE product_id = ?", productId);
        jdbc.update("DELETE FROM stk_lot WHERE item_id = ?", itemId);
        jdbc.update("DELETE FROM stk_item_stock WHERE item_id = ?", itemId);
        jdbc.update("DELETE FROM cat_product_composition WHERE product_id = ?", productId);
        jdbc.update("DELETE FROM cat_product WHERE product_id = ?", productId);
        jdbc.update("DELETE FROM cat_item WHERE item_id = ?", itemId);
        jdbc.update("DELETE FROM cus_destination WHERE customer_id = ?", customerId);
        jdbc.update("DELETE FROM cus_customer WHERE customer_id = ?", customerId);
    }

    private PlaceCommand command(String orderKey) {
        return new PlaceCommand(customerId, orderKey, productId, "山田花子", "東京都千代田区 1-1", "03-0000-0000",
                DELIVERY, null);
    }

    private int ordersOfProduct() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM ord_order WHERE product_id = ?", Integer.class, productId);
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
    void 同じ在庫を奪い合う注文は_在庫の範囲だけが受け付けられ_受け付けなかった注文は何も残さない() throws Exception {
        int stockQuantity = 5;
        prepare(stockQuantity);

        List<Callable<PlaceResult>> tasks = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            String key = UUID.randomUUID().toString();
            tasks.add(() -> orders.place(command(key)));
        }
        List<PlaceResult> results = runConcurrently(tasks);

        long placed = results.stream().filter(r -> r instanceof PlaceResult.Placed).count();
        assertThat(placed).isEqualTo(stockQuantity);
        assertThat(results.stream().filter(r -> r instanceof PlaceResult.Rejected).count())
                .isEqualTo(THREADS - stockQuantity);
        assertThat(ordersOfProduct()).isEqualTo(stockQuantity);
        // 同じ届け先の同時の保存でも、1 件にまとまる（行ロックと NOT EXISTS・UNIQUE）
        assertThat(customers.destinations(customerId)).hasSize(1);
        assertThat(jdbc.queryForObject("SELECT COALESCE(SUM(quantity), 0) FROM stk_reservation WHERE item_id = ?",
                Integer.class, itemId)).isEqualTo(stockQuantity);
    }

    @Test
    void 同じ注文キーの注文が同時に確定されても_受注と確保は1件だけで_負けた側は受け付け済みと伝えられる() throws Exception {
        prepare(10);
        String key = UUID.randomUUID().toString();

        List<Callable<Object>> tasks = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            tasks.add(() -> {
                try {
                    return orders.place(command(key));
                } catch (OrderService.OrderViolation e) {
                    return e;
                }
            });
        }
        List<Object> results = runConcurrently(tasks);

        // 勝った側（または後から重複を見つけた側）は受け付け済みの受注 ID を返し、同時に負けた側は業務エラーになる
        List<PlaceResult.Placed> placed = results.stream().filter(PlaceResult.Placed.class::isInstance)
                .map(PlaceResult.Placed.class::cast).toList();
        assertThat(placed).isNotEmpty();
        assertThat(placed.stream().map(PlaceResult.Placed::orderId).distinct().count()).isEqualTo(1);
        assertThat(results.stream().filter(r -> !(r instanceof PlaceResult.Placed)))
                .allSatisfy(r -> assertThat(r).isInstanceOfSatisfying(OrderService.OrderViolation.class,
                        e -> assertThat(e.field()).isEqualTo("orderKey")));
        assertThat(ordersOfProduct()).isEqualTo(1);
        assertThat(customers.destinations(customerId)).hasSize(1);
        assertThat(jdbc.queryForObject("SELECT COALESCE(SUM(quantity), 0) FROM stk_reservation WHERE item_id = ?",
                Integer.class, itemId)).isEqualTo(1);
    }
}
