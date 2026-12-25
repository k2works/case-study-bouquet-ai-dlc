package com.example.bouquet.procurement.application;

import com.example.bouquet.catalog.application.CatalogService;
import com.example.bouquet.procurement.domain.model.DomainViolation;
import com.example.bouquet.procurement.domain.model.purchaseorder.OrderStatus;
import com.example.bouquet.procurement.domain.model.purchaseorder.PurchaseOrder;
import com.example.bouquet.stock.application.StockService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 発注の契約の結合テスト（H2）。在庫との連携を、同じトランザクションで確かめる。今日は 2026-06-01。 */
@SpringBootTest
@Transactional
class ProcurementServiceTest {

    @MockitoBean
    Clock clock;
    @Autowired
    ProcurementService procurement;
    @Autowired
    StockService stock;
    @Autowired
    CatalogService catalog;

    private long supplierId;
    private long itemId;

    private static LocalDate d(int day) {
        return LocalDate.of(2026, 6, day);
    }

    private void today(String instant) {
        org.mockito.Mockito.when(clock.instant()).thenReturn(Instant.parse(instant));
        org.mockito.Mockito.when(clock.getZone()).thenReturn(ZoneId.of("UTC"));
    }

    @BeforeEach
    void setUp() {
        today("2026-06-01T00:00:00Z");
        supplierId = catalog.registerSupplier("発注試験の花市場", null).id().value();
        itemId = catalog.registerItem("発注試験のバラ", 7, 10, 3, supplierId).id().value();
    }

    @Test
    void 発注を登録すると入荷予定が在庫推移に反映される() {
        PurchaseOrder order = procurement.place(itemId, supplierId, 20, d(5));

        assertThat(order.id()).isNotNull();
        assertThat(order.status()).isEqualTo(OrderStatus.ORDERED);
        assertThat(stock.projection(itemId, d(1), d(7)).day(d(5)).arrivalQuantity()).isEqualTo(20);
    }

    @Test
    void 条件を満たさない発注は登録されず_入荷予定も増えない() {
        assertThatThrownBy(() -> procurement.place(itemId, supplierId, 25, d(5)))
                .isInstanceOf(DomainViolation.class);
        assertThatThrownBy(() -> procurement.place(itemId, supplierId, 20, d(3)))
                .isInstanceOf(DomainViolation.class);
        assertThat(stock.projection(itemId, d(1), d(7)).days()).allMatch(day -> day.arrivalQuantity() == 0);
    }

    @Test
    void 登録されていない単品には発注できない() {
        assertThatThrownBy(() -> procurement.place(987654L, supplierId, 20, d(5)))
                .isInstanceOf(DomainViolation.class);
    }

    @Test
    void 入荷を登録すると発注が入荷済になり_入荷予定がロットに置き換わる() {
        PurchaseOrder order = procurement.place(itemId, supplierId, 20, d(5));
        today("2026-06-05T00:00:00Z");

        PurchaseOrder received = procurement.receive(order.id().value(), d(5), 18, "2 本欠け");

        assertThat(received.status()).isEqualTo(OrderStatus.RECEIVED);
        assertThat(received.arrival().orElseThrow().difference()).isEqualTo(-2);
        var projection = stock.projection(itemId, d(5), d(6));
        assertThat(projection.day(d(5)).arrivalQuantity()).isZero();
        assertThat(projection.day(d(5)).projectedQuantity()).isEqualTo(18);
        assertThat(stock.stockOf(itemId).lots()).singleElement().satisfies(lot -> {
            assertThat(lot.expiryDate()).isEqualTo(d(12));
            assertThat(lot.quantity()).isEqualTo(18);
        });
    }

    @Test
    void 入荷済の発注には入荷を登録できず_ロットも増えない() {
        PurchaseOrder order = procurement.place(itemId, supplierId, 20, d(5));
        today("2026-06-05T00:00:00Z");
        procurement.receive(order.id().value(), d(5), 20, null);

        assertThatThrownBy(() -> procurement.receive(order.id().value(), d(5), 20, null))
                .isInstanceOf(DomainViolation.class);
        assertThat(stock.stockOf(itemId).lots()).hasSize(1);
    }

    @Test
    void 存在しない発注に入荷は登録できない() {
        assertThatThrownBy(() -> procurement.receive(987654L, d(1), 20, null))
                .isInstanceOf(DomainViolation.class);
    }

    @Test
    void 発注の一覧と検索() {
        PurchaseOrder order = procurement.place(itemId, supplierId, 20, d(5));

        assertThat(procurement.list()).extracting(o -> o.id()).contains(order.id());
        assertThat(procurement.find(order.id().value())).isPresent();
    }
}
