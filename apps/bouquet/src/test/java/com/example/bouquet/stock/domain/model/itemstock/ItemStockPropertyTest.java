package com.example.bouquet.stock.domain.model.itemstock;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** 確保の判定の性質。どんな入荷・確保の並びでも、受け付けた計画は、どの日も満たせる。 */
class ItemStockPropertyTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 6, 1);
    private static final int HORIZON = 12;

    record Arrival(int dayOffset, int quantity, int shelfLife) {
    }

    record Request(int dayOffset, int quantity) {
    }

    @Provide
    Arbitrary<List<Arrival>> arrivals() {
        return Arbitraries.integers().between(0, 8).flatMap(day ->
                Arbitraries.integers().between(1, 20).flatMap(quantity ->
                        Arbitraries.integers().between(1, 6).map(shelf -> new Arrival(day, quantity, shelf))))
                .list().ofMaxSize(6);
    }

    @Provide
    Arbitrary<List<Request>> requests() {
        return Arbitraries.integers().between(0, HORIZON).flatMap(day ->
                Arbitraries.integers().between(1, 15).map(quantity -> new Request(day, quantity)))
                .list().ofMaxSize(15);
    }

    private static ItemStock stockOf(List<Arrival> arrivals) {
        ItemStock stock = ItemStock.empty(new ItemStockId(1L));
        long purchaseOrder = 1;
        for (Arrival a : arrivals) {
            stock.receive(purchaseOrder++, TODAY.plusDays(a.dayOffset()), a.quantity(), a.shelfLife());
        }
        return stock;
    }

    @Property
    void 受け付けた確保の計画は_どの日も満たせる(@ForAll("arrivals") List<Arrival> arrivals,
                                             @ForAll("requests") List<Request> requests) {
        ItemStock stock = stockOf(arrivals);
        long orderId = 1;
        for (Request r : requests) {
            stock.reserve(orderId++, TODAY.plusDays(r.dayOffset()), r.quantity(), TODAY);

            assertThat(stock.project(TODAY, TODAY.plusDays(HORIZON + 1)).holds()).isTrue();
        }
    }

    @Property
    void 拒否した確保は_状態を変えない(@ForAll("arrivals") List<Arrival> arrivals,
                                         @ForAll("requests") List<Request> requests) {
        ItemStock stock = stockOf(arrivals);
        long orderId = 1;
        for (Request r : requests) {
            int before = stock.reservations().size();
            ReserveResult result = stock.reserve(orderId++, TODAY.plusDays(r.dayOffset()), r.quantity(), TODAY);

            int expected = result instanceof ReserveResult.Accepted ? before + 1 : before;
            assertThat(stock.reservations()).hasSize(expected);
        }
    }

    @Property
    void 解放しても計画は成り立つ(@ForAll("arrivals") List<Arrival> arrivals,
                                 @ForAll("requests") List<Request> requests) {
        ItemStock stock = stockOf(arrivals);
        long orderId = 1;
        for (Request r : requests) {
            stock.reserve(orderId++, TODAY.plusDays(r.dayOffset()), r.quantity(), TODAY);
        }
        for (long id = 1; id < orderId; id++) {
            final long target = id;
            int before = stock.reservations().size();
            boolean existed = stock.reservations().stream().anyMatch(r -> r.orderId() == target);
            stock.release(id);

            // 解放するのはその受注の確保だけ（あれば 1 件減り、なければ変わらない）
            assertThat(stock.reservations()).hasSize(existed ? before - 1 : before);
            assertThat(stock.project(TODAY, TODAY.plusDays(HORIZON + 1)).holds()).isTrue();
        }
        assertThat(stock.reservations()).isEmpty();
    }

    @Property
    void 確保した合計は_使える在庫を超えない(@ForAll("arrivals") List<Arrival> arrivals,
                                            @ForAll("requests") List<Request> requests) {
        ItemStock stock = stockOf(arrivals);
        long orderId = 1;
        for (Request r : requests) {
            stock.reserve(orderId++, TODAY.plusDays(r.dayOffset()), r.quantity(), TODAY);
        }
        int reserved = stock.reservations().stream().mapToInt(x -> x.quantity()).sum();
        int received = arrivals.stream().mapToInt(Arrival::quantity).sum();

        assertThat(reserved).isLessThanOrEqualTo(received);
    }
}
