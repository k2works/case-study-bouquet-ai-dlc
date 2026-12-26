package com.example.bouquet.shipping.application;

import com.example.bouquet.catalog.application.CatalogService;
import com.example.bouquet.catalog.domain.model.item.ItemId;
import com.example.bouquet.catalog.domain.model.product.CompositionLine;
import com.example.bouquet.order.application.OrderService;
import com.example.bouquet.order.application.OrderService.PlaceCommand;
import com.example.bouquet.order.application.OrderService.PlaceResult;
import com.example.bouquet.shipping.domain.model.shipment.ShipmentRepository.DuplicateShipment;
import com.example.bouquet.stock.application.StockService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 出荷の登録の原子性。消し込みと受注の更新のあとで出荷の保存が失敗したら、全部が戻ること。
 *
 * <p>トランザクションの境界を確かめるため、テスト自体はトランザクションの外で動く（コミットされた実データ）。
 * 作ったデータは、自分で消す。
 */
@SpringBootTest
class ShippingServiceRollbackTest {

    @MockitoBean
    Clock clock;
    @Autowired
    ShippingService shipping;
    @Autowired
    OrderService orders;
    @Autowired
    StockService stock;
    @Autowired
    CatalogService catalog;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    com.example.bouquet.customer.application.CustomerService customers;

    private long itemId;
    private long productId;
    private long orderId;
    private long customerId;

    @BeforeEach
    void setUp() {
        org.mockito.Mockito.when(clock.getZone()).thenReturn(ZoneId.of("UTC"));
        org.mockito.Mockito.when(clock.instant()).thenReturn(Instant.parse("2026-06-01T01:00:00Z"));
        String suffix = Long.toString(System.nanoTime());
        long supplierId = catalog.registerSupplier("巻き戻し試験の仕入先" + suffix, null).id().value();
        itemId = catalog.registerItem("巻き戻し試験の単品" + suffix, 14, 10, 2, supplierId).id().value();
        stock.receive(itemId, itemId, LocalDate.of(2026, 6, 1), 10);
        productId = catalog.registerProduct("巻き戻し試験の商品" + suffix, 3000,
                List.of(new CompositionLine(new ItemId(itemId), 3))).id().value();
        customerId = customers.registerPhoneCustomer("巻き戻し試験の得意先", "090-0000-" + suffix.substring(suffix.length() - 4));
        orderId = ((PlaceResult.Placed) orders.place(new PlaceCommand(customerId, "rollback-" + suffix, productId, "山田花子",
                "東京都千代田区 1-1", "03-0000-0000", LocalDate.of(2026, 6, 10), null))).orderId();
        org.mockito.Mockito.when(clock.instant()).thenReturn(Instant.parse("2026-06-09T01:00:00Z"));
    }

    @AfterEach
    void cleanUp() {
        // 固定名の H2 は JVM 内で共有される。コミットしたデータは、他のテストを狂わせるため消す
        jdbc.update("DELETE FROM shp_shipment WHERE order_id = ?", orderId);
        jdbc.update("DELETE FROM stk_reservation WHERE item_id = ?", itemId);
        jdbc.update("DELETE FROM ord_order_line WHERE order_id = ?", orderId);
        jdbc.update("DELETE FROM ord_order WHERE order_id = ?", orderId);
        jdbc.update("DELETE FROM stk_lot WHERE item_id = ?", itemId);
        jdbc.update("DELETE FROM stk_item_stock WHERE item_id = ?", itemId);
        jdbc.update("DELETE FROM cat_product_composition WHERE product_id = ?", productId);
        jdbc.update("DELETE FROM cat_product WHERE product_id = ?", productId);
        jdbc.update("DELETE FROM cat_item WHERE item_id = ?", itemId);
        jdbc.update("DELETE FROM cus_destination WHERE customer_id = ?", customerId);
        jdbc.update("DELETE FROM cus_customer WHERE customer_id = ?", customerId);
    }

    @Test
    void 出荷の保存が失敗したら_消し込みも受注の更新も戻る() {
        // 同じ受注の出荷がすでにあるという異常な状態を作り、最後の保存を失敗させる
        jdbc.update("INSERT INTO shp_shipment (order_id, ship_date, shipped_at) VALUES (?, DATE '2026-06-09', "
                + "TIMESTAMP '2026-06-09 00:00:00')", orderId);

        assertThatThrownBy(() -> shipping.register(orderId)).isInstanceOf(DuplicateShipment.class);

        assertThat(orders.findById(orderId)).get().extracting(OrderService.OrderView::statusLabel)
                .isEqualTo("受注済");
        assertThat(jdbc.queryForObject("SELECT SUM(quantity) FROM stk_lot WHERE item_id = ?", Integer.class, itemId))
                .isEqualTo(10);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM stk_reservation WHERE item_id = ?", Integer.class,
                itemId)).isEqualTo(1);
    }
}
