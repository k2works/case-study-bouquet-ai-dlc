package com.example.bouquet.datechange.application;

import com.example.bouquet.catalog.application.CatalogService;
import com.example.bouquet.catalog.domain.model.item.ItemId;
import com.example.bouquet.catalog.domain.model.product.CompositionLine;
import com.example.bouquet.customer.application.CustomerService;
import com.example.bouquet.datechange.application.DateChangeService.DateChangeViolation;
import com.example.bouquet.datechange.domain.model.request.DateChangeRequestRepository;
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
    @MockitoSpyBean
    DateChangeRequestRepository requestRepository;
    @Autowired
    DateChangeService changes;
    @Autowired
    OrderService orders;
    @MockitoSpyBean
    StockService stock;
    @Autowired
    CatalogService catalog;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    CustomerService customers;

    private long supplierId;
    private long itemId;
    private long supplier2Id;
    private long item2Id;
    private long product2Id;
    private long order2Id;
    private long productId;
    private long orderId;
    private long customerId;

    @BeforeEach
    void setUp() {
        Mockito.when(clock.getZone()).thenReturn(ZoneId.of("UTC"));
        Mockito.when(clock.instant()).thenReturn(Instant.parse("2026-06-01T01:00:00Z"));
        String suffix = Long.toString(System.nanoTime());
        supplierId = catalog.registerSupplier("変更の巻き戻し試験の仕入先" + suffix, null).id().value();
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
        jdbc.update("DELETE FROM dch_date_change_request WHERE order_id IN (?, ?)", orderId, order2Id);
        if (order2Id != 0) {
            jdbc.update("DELETE FROM stk_reservation WHERE order_id = ?", order2Id);
            jdbc.update("DELETE FROM ord_order_line WHERE order_id = ?", order2Id);
            jdbc.update("DELETE FROM ord_order WHERE order_id = ?", order2Id);
            jdbc.update("DELETE FROM stk_lot WHERE item_id = ?", item2Id);
            jdbc.update("DELETE FROM stk_item_stock WHERE item_id = ?", item2Id);
            jdbc.update("DELETE FROM cat_product_composition WHERE product_id = ?", product2Id);
            jdbc.update("DELETE FROM cat_product WHERE product_id = ?", product2Id);
            jdbc.update("DELETE FROM cat_item WHERE item_id = ?", item2Id);
        }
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
        jdbc.update("DELETE FROM cat_supplier WHERE supplier_id IN (?, ?)", supplierId, supplier2Id);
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

    @Test
    void 申込の確定が競り負けたら_確保の移動も受注の更新も戻る() {
        long requestId = changes.request(customerId, orderId, LocalDate.of(2026, 6, 12));
        // 確定の最後（申込の確定）で、ほかの操作が先に判断していた（更新件数 0）状態を作る
        Mockito.doReturn(false).when(requestRepository).decide(Mockito.any());

        assertThatThrownBy(() -> changes.confirm(requestId, "staff-1")).isInstanceOf(DateChangeViolation.class);

        assertThat(jdbc.queryForObject("SELECT ship_date FROM stk_reservation WHERE order_id = ?", LocalDate.class,
                orderId)).isEqualTo(LocalDate.of(2026, 6, 9));
        assertThat(jdbc.queryForObject("SELECT status FROM dch_date_change_request WHERE request_id = ?",
                String.class, requestId)).isEqualTo("REQUESTED");
        assertThat(orders.findById(orderId).orElseThrow().deliveryDate()).isEqualTo(LocalDate.of(2026, 6, 10));
        assertThat(orders.findById(orderId).orElseThrow().changeCount()).isZero();
    }

    @Test
    void 在庫の契約が違反を返したら_確保も受注も申込も変わらない() {
        long requestId = changes.request(customerId, orderId, LocalDate.of(2026, 6, 12));
        Mockito.doThrow(new StockService.StockViolation("shipDate", "出荷日が不正です")).when(stock)
                .move(Mockito.anyLong(), Mockito.any(), Mockito.anyList());

        assertThatThrownBy(() -> changes.confirm(requestId, "staff-1")).isInstanceOf(DateChangeViolation.class);

        assertThat(jdbc.queryForObject("SELECT ship_date FROM stk_reservation WHERE order_id = ?", LocalDate.class,
                orderId)).isEqualTo(LocalDate.of(2026, 6, 9));
        assertThat(jdbc.queryForObject("SELECT status FROM dch_date_change_request WHERE request_id = ?",
                String.class, requestId)).isEqualTo("REQUESTED");
        assertThat(orders.findById(orderId).orElseThrow().deliveryDate()).isEqualTo(LocalDate.of(2026, 6, 10));
    }

    @Test
    void 複数の単品の2つ目が足りないとき_不可になり_1つ目の確保も動かない() {
        String suffix = Long.toString(System.nanoTime());
        supplier2Id = catalog.registerSupplier("複数単品の仕入先" + suffix, null).id().value();
        item2Id = catalog.registerItem("複数単品の2つ目" + suffix, 14, 10, 2, supplier2Id).id().value();
        // 2つ目の単品は、元の出荷日（6/9）には足りるが、新しい出荷日（6/11）には足りない（6/10 に期限を迎える）
        stock.receive(item2Id, item2Id, LocalDate.of(2026, 6, 1), 3);
        product2Id = catalog.registerProduct("複数単品の商品" + suffix, 4000,
                List.of(new CompositionLine(new ItemId(itemId), 1), new CompositionLine(new ItemId(item2Id), 3)))
                .id().value();
        order2Id = ((PlaceResult.Placed) orders.place(new PlaceCommand(customerId, "chg-multi-" + suffix, product2Id,
                "山田花子", "東京都千代田区 1-1", "03-0000-0000", LocalDate.of(2026, 6, 10), null))).orderId();
        // 在庫を、新しい出荷日に足りない状態にする（2つ目のロットを、新しい出荷日の前に期限切れにする）
        jdbc.update("UPDATE stk_lot SET expiry_date = ? WHERE item_id = ?", LocalDate.of(2026, 6, 10), item2Id);
        long requestId = changes.request(customerId, order2Id, LocalDate.of(2026, 6, 12));

        DateChangeService.DecisionResult result = changes.confirm(requestId, "staff-1");

        assertThat(result).isInstanceOf(DateChangeService.DecisionResult.ShortOfStock.class);
        assertThat(((DateChangeService.DecisionResult.ShortOfStock) result).itemName()).startsWith("複数単品の2つ目");
        assertThat(jdbc.queryForList("SELECT item_id, ship_date, quantity FROM stk_reservation WHERE order_id = ?",
                order2Id)).hasSize(2).allSatisfy(row -> assertThat(row.get("SHIP_DATE").toString())
                .isEqualTo("2026-06-09"));
        assertThat(jdbc.queryForObject("SELECT status FROM dch_date_change_request WHERE request_id = ?",
                String.class, requestId)).isEqualTo("REJECTED");
        assertThat(orders.findById(order2Id).orElseThrow().deliveryDate()).isEqualTo(LocalDate.of(2026, 6, 10));
        assertThat(orders.findById(order2Id).orElseThrow().changeCount()).isZero();
    }

    @Test
    void 期限切れの申込を閉じる更新が競り負けたら_閉じた件数に数えない() {
        long requestId = changes.request(customerId, orderId, LocalDate.of(2026, 6, 12));
        Mockito.when(clock.instant()).thenReturn(Instant.parse("2026-06-09T01:00:00Z"));
        Mockito.doReturn(false).when(requestRepository).decide(Mockito.any());

        assertThat(changes.closeExpired()).isEmpty();

        assertThat(jdbc.queryForObject("SELECT status FROM dch_date_change_request WHERE request_id = ?",
                String.class, requestId)).isEqualTo("REQUESTED");
    }
}
