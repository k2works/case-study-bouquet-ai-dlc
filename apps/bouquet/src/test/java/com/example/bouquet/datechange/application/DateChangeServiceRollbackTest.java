package com.example.bouquet.datechange.application;

import com.example.bouquet.catalog.application.CatalogService;
import com.example.bouquet.catalog.domain.model.item.ItemId;
import com.example.bouquet.catalog.domain.model.product.CompositionLine;
import com.example.bouquet.customer.application.CustomerService;
import com.example.bouquet.datechange.application.DateChangeService.DateChangeViolation;
import com.example.bouquet.order.application.OrderService;
import com.example.bouquet.order.application.OrderService.PlaceCommand;
import com.example.bouquet.order.application.OrderService.PlaceResult;
import com.example.bouquet.order.domain.model.order.OrderRepository;
import com.example.bouquet.stock.application.StockService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 届け日の変更の確定の原子性。確保の移動のあとで受注の更新が失敗したら、全部が戻ること（ADR-0010）。
 *
 * <p>トランザクションの境界を確かめるため、テスト自体はトランザクションの外で動く（コミットされた実データ）。
 * 作ったデータは、自分で消す。
 */
@SpringBootTest
class DateChangeServiceRollbackTest {

    @MockitoBean
    Clock clock;
    @MockitoSpyBean
    OrderRepository orderRepository;
    @Autowired
    DateChangeService changes;
    @Autowired
    OrderService orders;
    @Autowired
    StockService stock;
    @Autowired
    CatalogService catalog;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    CustomerService customers;

    private long itemId;
    private long productId;
    private long orderId;
    private long customerId;

    @BeforeEach
    void setUp() {
        Mockito.when(clock.getZone()).thenReturn(ZoneId.of("UTC"));
        Mockito.when(clock.instant()).thenReturn(Instant.parse("2026-06-01T01:00:00Z"));
        String suffix = Long.toString(System.nanoTime());
        long supplierId = catalog.registerSupplier("変更の巻き戻し試験の仕入先" + suffix, null).id().value();
        itemId = catalog.registerItem("変更の巻き戻し試験の単品" + suffix, 14, 10, 2, supplierId).id().value();
        stock.receive(itemId, itemId, LocalDate.of(2026, 6, 1), 10);
        productId = catalog.registerProduct("変更の巻き戻し試験の商品" + suffix, 3000,
                List.of(new CompositionLine(new ItemId(itemId), 3))).id().value();
        customerId = customers.registerPhoneCustomer("変更の巻き戻し試験の得意先",
                "090-1111-" + suffix.substring(suffix.length() - 4));
        orderId = ((PlaceResult.Placed) orders.place(new PlaceCommand(customerId, "chg-rollback-" + suffix, productId,
                "山田花子", "東京都千代田区 1-1", "03-0000-0000", LocalDate.of(2026, 6, 10), null))).orderId();
    }

    @AfterEach
    void cleanUp() {
        // 固定名の H2 は JVM 内で共有される。コミットしたデータは、他のテストを狂わせるため消す
        jdbc.update("DELETE FROM dch_date_change_request WHERE order_id = ?", orderId);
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
    void 受注の更新が競り負けたら_確保の移動も申込の確定も戻る() {
        long requestId = changes.request(customerId, orderId, LocalDate.of(2026, 6, 12));
        // 確定の間に、出荷や別の変更が先に受注を更新していた（更新件数 0）状態を作る
        Mockito.doReturn(false).when(orderRepository).applyDeliveryDateChange(Mockito.any(), Mockito.any());

        assertThatThrownBy(() -> changes.confirm(requestId, "staff-1")).isInstanceOf(DateChangeViolation.class);

        assertThat(jdbc.queryForObject("SELECT ship_date FROM stk_reservation WHERE order_id = ?", LocalDate.class,
                orderId)).isEqualTo(LocalDate.of(2026, 6, 9));
        assertThat(jdbc.queryForObject("SELECT status FROM dch_date_change_request WHERE request_id = ?",
                String.class, requestId)).isEqualTo("REQUESTED");
        assertThat(jdbc.queryForObject("SELECT open_order_id FROM dch_date_change_request WHERE request_id = ?",
                Long.class, requestId)).isEqualTo(orderId);
        assertThat(orders.findById(orderId).orElseThrow().deliveryDate()).isEqualTo(LocalDate.of(2026, 6, 10));
        assertThat(orders.findById(orderId).orElseThrow().changeCount()).isZero();
    }
}
