package com.example.bouquet.shipping.application;

import com.example.bouquet.order.application.OrderService;
import com.example.bouquet.order.application.OrderService.ShipResult;
import com.example.bouquet.shipping.application.ShippingService.RegisterResult;
import com.example.bouquet.shipping.application.ShippingService.ShippingViolation;
import com.example.bouquet.shipping.domain.model.shipment.ShipmentRepository;
import com.example.bouquet.stock.application.StockService;
import com.example.bouquet.stock.application.StockService.ConsumeOutcome;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 同時実行で通る競合の分岐を、モックで決定的に固定する。 */
class ShippingServiceBranchTest {

    private static final long ORDER_ID = 7L;
    private static final ShipResult SHIPPABLE = new ShipResult.Shipped(List.of(1L), LocalDate.of(2026, 6, 9));

    private final OrderService orders = mock(OrderService.class);
    private final StockService stock = mock(StockService.class);
    private final ShipmentRepository shipments = mock(ShipmentRepository.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-06-09T01:00:00Z"), ZoneId.of("UTC"));
    private final ShippingService shipping = new ShippingService(orders, stock, shipments, clock);

    @Test
    void 消し込みで確保がなく_受注が出荷済になっていれば_冪等な結果を返す() {
        when(orders.checkShippable(ORDER_ID)).thenReturn(SHIPPABLE, new ShipResult.AlreadyShipped());
        when(stock.consume(ORDER_ID, List.of(1L))).thenReturn(new ConsumeOutcome.NotReserved());

        assertThat(shipping.register(ORDER_ID)).isInstanceOf(RegisterResult.AlreadyShipped.class);
        verify(shipments, never()).save(any());
    }

    @Test
    void 消し込みで確保がなく_受注が出荷済でもなければ_確保の欠落として拒否する() {
        when(orders.checkShippable(ORDER_ID)).thenReturn(SHIPPABLE);
        when(stock.consume(ORDER_ID, List.of(1L))).thenReturn(new ConsumeOutcome.NotReserved());

        assertThatThrownBy(() -> shipping.register(ORDER_ID)).isInstanceOf(ShippingViolation.class)
                .hasMessageContaining("確保がありません");
    }

    @Test
    void 消し込みのあとで受注の更新が競合したら_例外にして_出荷を保存しない() {
        when(orders.checkShippable(ORDER_ID)).thenReturn(SHIPPABLE);
        when(stock.consume(ORDER_ID, List.of(1L))).thenReturn(new ConsumeOutcome.Consumed());
        when(orders.markShipped(ORDER_ID)).thenReturn(new ShipResult.AlreadyShipped());

        assertThatThrownBy(() -> shipping.register(ORDER_ID)).isInstanceOf(IllegalStateException.class);
        verify(shipments, never()).save(any());
    }
}
