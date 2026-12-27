package com.example.bouquet.datechange.application;

import com.example.bouquet.catalog.application.CatalogService;
import com.example.bouquet.catalog.domain.model.item.ItemId;
import com.example.bouquet.catalog.domain.model.product.CompositionLine;
import com.example.bouquet.customer.application.CustomerService;
import com.example.bouquet.datechange.application.DateChangeService.DateChangeViolation;
import com.example.bouquet.datechange.application.DateChangeService.DecisionResult;
import com.example.bouquet.order.application.OrderService;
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
 * 並行の届け日の変更のシナリオ。H2 と PostgreSQL の両方で、同じシナリオを実行して差を比べる。
 * 各テストはコミットされた実データで動くので、単品・商品は実行ごとに別の名前で作る。今日は 2026-06-01。
 * 受注 1 件の構成は単品 1 本。ロットは 6/1 入荷（品質維持 14 日）で、出荷日 6/14 まで使える。
 */
abstract class ConcurrentDateChangeScenarios {

    private static final int THREADS = 12;
    private static final LocalDate DELIVERY = LocalDate.of(2026, 6, 10);
    private static final LocalDate EARLIER = LocalDate.of(2026, 6, 8);

    @MockitoBean
    Clock clock;
    @Autowired
    DateChangeService changes;
    @Autowired
    OrderService orders;
    @Autowired
    CatalogService catalog;
    @Autowired
    StockService stock;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    CustomerService customers;

    private long supplierId;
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
        supplierId = catalog.registerSupplier("並行変更の仕入先" + suffix, null).id().value();
        itemId = catalog.registerItem("並行変更の単品" + suffix, 14, 10, 2, supplierId).id().value();
        stock.receive(itemId, itemId, LocalDate.of(2026, 6, 1), stockQuantity);
        customerId = customers.registerPhoneCustomer("並行変更の得意先", "090-2222-" + suffix.substring(suffix.length() - 4));
        productId = catalog.registerProduct("並行変更の商品" + suffix, 3000,
                List.of(new CompositionLine(new ItemId(itemId), 1))).id().value();
    }

    @AfterEach
    void cleanUp() {
        // 固定名の H2 は JVM 内で共有される。コミットしたデータは、他のテストの件数の検証を狂わせるため消す
        jdbc.update("DELETE FROM dch_date_change_request WHERE order_id IN "
                + "(SELECT order_id FROM ord_order WHERE product_id = ?)", productId);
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
        jdbc.update("DELETE FROM cat_supplier WHERE supplier_id = ?", supplierId);
    }

    private PlaceCommand command(LocalDate delivery) {
        return new PlaceCommand(customerId, UUID.randomUUID().toString(), productId, "山田花子", "東京都千代田区 1-1",
                "03-0000-0000", delivery, null);
    }

    private long place(LocalDate delivery) {
        return ((PlaceResult.Placed) orders.place(command(delivery))).orderId();
    }

    private LocalDate reservedShipDate(long orderId) {
        return jdbc.queryForObject("SELECT ship_date FROM stk_reservation WHERE order_id = ?", LocalDate.class,
                orderId);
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
    void 同じ申込が同時に確定されても_確定は1回だけで_受注の変更回数は1_負けた側は判断済みと伝えられる() throws Exception {
        prepare(10);
        long orderId = place(DELIVERY);
        long requestId = changes.request(customerId, orderId, EARLIER);

        List<Callable<DecisionResult>> tasks = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            tasks.add(() -> changes.confirm(requestId, "staff"));
        }
        List<DecisionResult> results = runConcurrently(tasks);

        assertThat(results.stream().filter(DecisionResult.Confirmed.class::isInstance).count()).isEqualTo(1);
        assertThat(results.stream().filter(DecisionResult.AlreadyDecided.class::isInstance).count())
                .isEqualTo(THREADS - 1);
        OrderService.OrderView order = orders.findById(orderId).orElseThrow();
        assertThat(order.deliveryDate()).isEqualTo(EARLIER);
        assertThat(order.changeCount()).isEqualTo(1);
        assertThat(reservedShipDate(orderId)).isEqualTo(EARLIER.minusDays(1));
        assertThat(changes.findRequest(requestId).orElseThrow().statusLabel()).isEqualTo("確定");
    }

    @Test
    void 確定と不可が同時に来ても_判断は1回だけで_受注と確保は申込の結果と食い違わない() throws Exception {
        prepare(10);
        long orderId = place(DELIVERY);
        long requestId = changes.request(customerId, orderId, EARLIER);

        List<Callable<DecisionResult>> tasks = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            boolean confirm = i % 2 == 0;
            tasks.add(() -> confirm ? changes.confirm(requestId, "staff") : changes.reject(requestId, "staff"));
        }
        List<DecisionResult> results = runConcurrently(tasks);

        long decided = results.stream().filter(r -> r instanceof DecisionResult.Confirmed
                || r instanceof DecisionResult.Rejected).count();
        assertThat(decided).isEqualTo(1);
        assertThat(results.stream().filter(DecisionResult.AlreadyDecided.class::isInstance).count())
                .isEqualTo(THREADS - 1);
        OrderService.OrderView order = orders.findById(orderId).orElseThrow();
        boolean confirmed = changes.findRequest(requestId).orElseThrow().statusLabel().equals("確定");
        assertThat(order.deliveryDate()).isEqualTo(confirmed ? EARLIER : DELIVERY);
        assertThat(order.changeCount()).isEqualTo(confirmed ? 1 : 0);
        assertThat(reservedShipDate(orderId)).isEqualTo(order.shipDate());
    }

    @Test
    void 同じ受注への申込が同時に来ても_申込中は1件だけで_負けた側は申込中と伝えられる() throws Exception {
        prepare(10);
        long orderId = place(DELIVERY);

        List<Callable<Object>> tasks = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            tasks.add(() -> {
                try {
                    return changes.request(customerId, orderId, EARLIER);
                } catch (DateChangeViolation e) {
                    return e;
                }
            });
        }
        List<Object> results = runConcurrently(tasks);

        assertThat(results.stream().filter(Long.class::isInstance).count()).isEqualTo(1);
        assertThat(results.stream().filter(r -> !(r instanceof Long)))
                .allSatisfy(r -> assertThat(r).isInstanceOfSatisfying(DateChangeViolation.class,
                        e -> assertThat(e.field()).isEqualTo("orderId")));
        assertThat(changes.openRequests().stream().filter(r -> r.orderId() == orderId).count()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM dch_date_change_request WHERE order_id = ?",
                Integer.class, orderId)).isEqualTo(1);
    }

    @Test
    void 確定と不可と新しい注文が入り乱れても_デッドロックせず_確保の数量は受注の件数と一致する() throws Exception {
        prepare(60);
        int pairs = 6;
        List<Long> confirmIds = new ArrayList<>();
        List<Long> confirmOrders = new ArrayList<>();
        List<Long> rejectIds = new ArrayList<>();
        for (int i = 0; i < pairs; i++) {
            long a = place(DELIVERY);
            confirmOrders.add(a);
            confirmIds.add(changes.request(customerId, a, EARLIER));
            long b = place(DELIVERY);
            rejectIds.add(changes.request(customerId, b, EARLIER));
        }

        List<Callable<Object>> tasks = new ArrayList<>();
        for (long id : confirmIds) {
            tasks.add(() -> changes.confirm(id, "staff"));
        }
        for (long id : rejectIds) {
            tasks.add(() -> changes.reject(id, "staff"));
        }
        for (int i = 0; i < pairs; i++) {
            tasks.add(() -> orders.place(command(LocalDate.of(2026, 6, 11))));
        }
        List<Object> results = runConcurrently(tasks);

        assertThat(results.stream().filter(r -> r instanceof PlaceResult.Placed).count()).isEqualTo(pairs);
        assertThat(results.stream().filter(r -> r instanceof DecisionResult.Confirmed).count()).isEqualTo(pairs);
        int orderCount = jdbc.queryForObject("SELECT COUNT(*) FROM ord_order WHERE product_id = ?", Integer.class,
                productId);
        assertThat(orderCount).isEqualTo(pairs * 3);
        assertThat(jdbc.queryForObject("SELECT COALESCE(SUM(quantity), 0) FROM stk_reservation WHERE item_id = ?",
                Integer.class, itemId)).isEqualTo(orderCount);
        for (long orderId : confirmOrders) {
            OrderService.OrderView order = orders.findById(orderId).orElseThrow();
            assertThat(order.deliveryDate()).isEqualTo(EARLIER);
            assertThat(order.changeCount()).isEqualTo(1);
            assertThat(reservedShipDate(orderId)).isEqualTo(EARLIER.minusDays(1));
        }
        assertThat(changes.openRequests().stream().filter(r -> r.productName().startsWith("並行変更の商品")))
                .isEmpty();
    }

    @Test
    void 期限切れの申込に_自動クローズと確定と不可が同時に来ても_閉じるのは1回だけで_受注と確保は変わらない() throws Exception {
        prepare(10);
        long orderId = place(DELIVERY);
        long requestId = changes.request(customerId, orderId, EARLIER);
        // 元の出荷日（6/9）の当日になり、申込は期限切れになる
        org.mockito.Mockito.when(clock.instant()).thenReturn(Instant.parse("2026-06-09T01:00:00Z"));

        List<Callable<Object>> tasks = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            int kind = i % 3;
            tasks.add(() -> switch (kind) {
                case 0 -> changes.closeExpired();
                case 1 -> changes.confirm(requestId, "staff");
                default -> changes.reject(requestId, "staff");
            });
        }
        List<Object> results = runConcurrently(tasks);

        long closedByAuto = results.stream().filter(List.class::isInstance).mapToLong(r -> ((List<DateChangeService.RequestView>) r).stream()
                .filter(v -> v.requestId() == requestId).count()).sum();
        long closedByStaff = results.stream().filter(r -> r instanceof DecisionResult.Expired
                || r instanceof DecisionResult.Rejected).count();
        assertThat(closedByAuto + closedByStaff).as("申込を閉じた操作は 1 回だけ").isEqualTo(1);
        assertThat(results.stream().filter(DecisionResult.Confirmed.class::isInstance)).isEmpty();
        OrderService.OrderView order = orders.findById(orderId).orElseThrow();
        assertThat(order.deliveryDate()).isEqualTo(DELIVERY);
        assertThat(order.changeCount()).isZero();
        assertThat(reservedShipDate(orderId)).isEqualTo(DELIVERY.minusDays(1));
        assertThat(changes.findRequest(requestId).orElseThrow().statusLabel()).isEqualTo("不可");
    }
}
