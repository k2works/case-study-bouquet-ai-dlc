package com.example.bouquet.procurement.application;

import com.example.bouquet.catalog.application.CatalogService;
import com.example.bouquet.catalog.application.CatalogService.ItemInfo;
import com.example.bouquet.procurement.domain.model.DomainViolation;
import com.example.bouquet.procurement.domain.model.purchaseorder.PurchaseOrder;
import com.example.bouquet.procurement.domain.model.purchaseorder.PurchaseOrderId;
import com.example.bouquet.procurement.domain.model.purchaseorder.PurchaseOrderRepository;
import com.example.bouquet.stock.application.StockService;
import com.example.bouquet.stock.application.StockService.StockViolation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 在庫が発注の反映を拒んだとき、発注の画面が受け取れる自 Unit の違反として返すことの単体テスト。
 *
 * <p>在庫のドメインの型は、他の Unit に漏らさない。在庫の契約の例外（{@link StockViolation}）だけを変換する。
 */
class ProcurementServiceStockRejectionTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-06-01T00:00:00Z"), ZoneId.of("UTC"));

    private final PurchaseOrderRepository orders = mock(PurchaseOrderRepository.class);
    private final CatalogService catalog = mock(CatalogService.class);
    private final StockService stock = mock(StockService.class);
    private ProcurementService procurement;

    @BeforeEach
    void setUp() {
        procurement = new ProcurementService(orders, catalog, stock, CLOCK);
        when(catalog.findItemInfo(1L)).thenReturn(Optional.of(new ItemInfo(1L, "バラ", 7, 10, 3, 7L)));
        when(orders.save(any(PurchaseOrder.class))).thenAnswer(inv -> ((PurchaseOrder) inv.getArgument(0))
                .withId(new PurchaseOrderId(100L)));
    }

    @Test
    void 在庫が入荷予定を拒んだら_発注の違反として同じ項目名と文言で返す() {
        doThrow(new StockViolation("purchaseOrderId", "この発注の入荷予定はすでにあります"))
                .when(stock).registerExpectedArrival(anyLong(), anyLong(), any(LocalDate.class), anyInt());

        assertThatThrownBy(() -> procurement.place(1L, 7L, 20, LocalDate.of(2026, 6, 5)))
                .isInstanceOf(DomainViolation.class)
                .satisfies(e -> {
                    assertThat(((DomainViolation) e).field()).isEqualTo("purchaseOrderId");
                    assertThat(e).hasMessage("この発注の入荷予定はすでにあります");
                });
    }
}
