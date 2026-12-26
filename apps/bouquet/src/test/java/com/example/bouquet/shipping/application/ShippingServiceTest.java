package com.example.bouquet.shipping.application;

import com.example.bouquet.catalog.application.CatalogService;
import com.example.bouquet.catalog.domain.model.item.ItemId;
import com.example.bouquet.catalog.domain.model.product.CompositionLine;
import com.example.bouquet.customer.application.CustomerService;
import com.example.bouquet.order.application.OrderService;
import com.example.bouquet.order.application.OrderService.PlaceCommand;
import com.example.bouquet.order.application.OrderService.PlaceResult;
import com.example.bouquet.procurement.application.ProcurementService;
import com.example.bouquet.shipping.application.ShippingService.RegisterResult;
import com.example.bouquet.shipping.application.ShippingService.ShippingViolation;
import com.example.bouquet.shipping.domain.model.shipment.ShipmentRepository;
import com.example.bouquet.stock.application.StockService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 出荷の契約の結合テスト（H2）。受注・在庫・出荷を、同じトランザクションで確かめる。 */
@SpringBootTest
@Transactional
class ShippingServiceTest {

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
    ProcurementService procurement;
    @Autowired
    CustomerService customers;
    @Autowired
    ShipmentRepository shipments;
    @Autowired
    JdbcTemplate jdbc;

    private long roseId;
    private long productId;
    private long customerId;

    private static LocalDate d(int day) {
        return LocalDate.of(2026, 6, day);
    }

    private void now(String tokyoLocal) {
        Instant instant = java.time.LocalDateTime.parse(tokyoLocal).atZone(ZoneId.of("Asia/Tokyo")).toInstant();
        org.mockito.Mockito.when(clock.instant()).thenReturn(instant);
        org.mockito.Mockito.when(clock.getZone()).thenReturn(ZoneId.of("Asia/Tokyo"));
    }

    @BeforeEach
    void setUp() {
        now("2026-06-01T10:00:00");
        long supplierId = catalog.registerSupplier("出荷試験の花市場", null).id().value();
        roseId = catalog.registerItem("出荷試験のバラ", 7, 1, 1, supplierId).id().value();
        productId = catalog.registerProduct("出荷試験の花束", 5000, List.of(new CompositionLine(new ItemId(roseId), 3)))
                .id().value();
        customerId = customers.register("花子", "ship-hana", "correct-horse-1", null);
    }

    /** 6/2 入荷のロットを作る（期限は 6/9）。 */
    private void stockUp(int quantity) {
        long purchaseOrderId = procurement.place(roseId, catalog.findItemInfo(roseId).orElseThrow().supplierId(),
                quantity, d(2)).id().value();
        now("2026-06-02T09:00:00");
        procurement.receive(purchaseOrderId, d(2), quantity, null);
        now("2026-06-02T10:00:00");
    }

    /** 届け日 6/10（出荷日 6/9）の注文を受け付ける。 */
    private long place(String key) {
        PlaceResult result = orders.place(new PlaceCommand(customerId, key, productId, "山田花子",
                "東京都千代田区 1-1", "03-0000-0000", d(10), "おめでとう"));
        return ((PlaceResult.Placed) result).orderId();
    }

    private int rosesLeft() {
        return jdbc.queryForObject("SELECT COALESCE(SUM(quantity), 0) FROM stk_lot WHERE item_id = ?", Integer.class,
                roseId);
    }

    @Test
    void 出荷を登録すると_受注が出荷済になり_在庫が減り_確保が消え_出荷が残る() {
        stockUp(10);
        long orderId = place("k1");
        now("2026-06-09T10:00:00");

        RegisterResult result = shipping.register(orderId);

        assertThat(result).isInstanceOf(RegisterResult.Registered.class);
        assertThat(orders.findById(orderId)).get().extracting(OrderService.OrderView::statusLabel).isEqualTo("出荷済");
        assertThat(rosesLeft()).isEqualTo(7);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM stk_reservation WHERE order_id = ?", Integer.class,
                orderId)).isZero();
        assertThat(shipments.findByOrderId(orderId)).isPresent();
    }

    @Test
    void すでに出荷済の受注は_冪等な結果で返し_二重に消し込まない() {
        stockUp(10);
        long orderId = place("k1");
        now("2026-06-09T10:00:00");
        shipping.register(orderId);

        RegisterResult second = shipping.register(orderId);

        assertThat(second).isInstanceOf(RegisterResult.AlreadyShipped.class);
        assertThat(rosesLeft()).isEqualTo(7);
    }

    @Test
    void 出荷日が今日より後の受注は登録できず_何も変わらない() {
        stockUp(10);
        long orderId = place("k1");   // 今日は 6/2、出荷日は 6/9

        assertThatThrownBy(() -> shipping.register(orderId)).isInstanceOf(ShippingViolation.class)
                .hasMessageContaining("出荷日");
        assertThat(rosesLeft()).isEqualTo(10);
        assertThat(shipments.findByOrderId(orderId)).isEmpty();
    }

    @Test
    void 出荷日が過ぎた受注済は救済として登録できる() {
        stockUp(10);
        long orderId = place("k1");   // 出荷日 6/9
        jdbc.update("UPDATE stk_lot SET expiry_date = DATE '2026-06-20' WHERE item_id = ?", roseId);
        now("2026-06-10T09:00:00");   // 出荷日の翌日

        RegisterResult result = shipping.register(orderId);

        assertThat(result).isInstanceOf(RegisterResult.Registered.class);
        assertThat(shipments.findByOrderId(orderId)).get().extracting(s -> s.shipDate()).isEqualTo(d(9));
    }

    @Test
    void 実在庫が足りなければ登録されず_足りない単品を返し_何も変わらない() {
        stockUp(3);
        long orderId = place("k1");
        jdbc.update("UPDATE stk_lot SET quantity = 2 WHERE item_id = ?", roseId);   // 傷みなどで実在庫が減った
        now("2026-06-09T10:00:00");

        RegisterResult result = shipping.register(orderId);

        assertThat(result).isEqualTo(new RegisterResult.Insufficient("出荷試験のバラ", 2, 3));
        assertThat(orders.findById(orderId)).get().extracting(OrderService.OrderView::statusLabel).isEqualTo("受注済");
        assertThat(rosesLeft()).isEqualTo(2);
        assertThat(shipments.findByOrderId(orderId)).isEmpty();
    }

    @Test
    void 受注がなければ登録できない() {
        assertThatThrownBy(() -> shipping.register(999_999L)).isInstanceOf(ShippingViolation.class);
    }

    @Test
    void 出荷一覧は当日の出荷対象と_単品ごとの必要数量と_不足と_出荷漏れを返す() {
        stockUp(6);
        long due = place("k1");        // 出荷日 6/9（3 本）
        long due2 = place("k2");       // 出荷日 6/9（3 本。合計 6 本）
        jdbc.update("UPDATE stk_lot SET quantity = 5 WHERE item_id = ?", roseId);   // 傷みで 5 本に減った
        now("2026-06-09T10:00:00");

        var board = shipping.board();

        assertThat(board.date()).isEqualTo(d(9));
        assertThat(board.due()).extracting(OrderService.OrderView::orderId).containsExactly(due, due2);
        assertThat(board.overdue()).isEmpty();
        assertThat(board.needs()).singleElement().satisfies(n -> {
            assertThat(n.itemName()).isEqualTo("出荷試験のバラ");
            assertThat(n.required()).isEqualTo(6);
            assertThat(n.available()).isEqualTo(5);
            assertThat(n.insufficient()).isTrue();
        });
    }

    @Test
    void 出荷一覧は_不足の本数と_不足の影響を受ける受注と_出荷済の件数を返す() {
        stockUp(10);
        long first = place("k1");      // 出荷日 6/9（3 本）
        long second = place("k2");     // 出荷日 6/9（3 本）
        long shipped = place("k3");    // 出荷日 6/9（3 本。先に出荷を登録する）
        now("2026-06-09T10:00:00");
        shipping.register(shipped);
        jdbc.update("UPDATE stk_lot SET quantity = 4 WHERE item_id = ?", roseId);   // 出荷後の 7 本が、傷みで 4 本に減った

        var board = shipping.board();

        assertThat(board.shippedCount()).isEqualTo(1);
        assertThat(board.due()).extracting(OrderService.OrderView::orderId).containsExactly(first, second);
        assertThat(board.needs()).singleElement().satisfies(n -> {
            assertThat(n.required()).isEqualTo(6);
            assertThat(n.available()).isEqualTo(4);
            assertThat(n.shortfall()).isEqualTo(2);
        });
        assertThat(board.affectedOrderIds()).containsExactlyInAnyOrder(first, second);
    }

    @Test
    void 不足する単品を含まない受注は_影響を受ける受注に数えない() {
        // もう 1 つの単品（チューリップ）は十分にある。その商品の受注は、バラの不足の影響を受けない
        long supplierId = catalog.findItemInfo(roseId).orElseThrow().supplierId();
        long tulipId = catalog.registerItem("出荷試験のチューリップ", 7, 1, 1, supplierId).id().value();
        long tulipProductId = catalog.registerProduct("出荷試験のチューリップの花束", 3000,
                List.of(new CompositionLine(new ItemId(tulipId), 2))).id().value();
        long tulipPurchaseId = procurement.place(tulipId, supplierId, 20, d(2)).id().value();
        stockUp(10);
        procurement.receive(tulipPurchaseId, d(2), 20, null);
        long affected = place("k1");   // バラ 3 本（出荷日 6/9）
        long unaffected = ((PlaceResult.Placed) orders.place(new PlaceCommand(customerId, "k2", tulipProductId,
                "山田花子", "東京都千代田区 1-1", "03-0000-0000", d(10), null))).orderId();
        jdbc.update("UPDATE stk_lot SET quantity = 1 WHERE item_id = ?", roseId);   // バラが傷んで不足する
        now("2026-06-09T10:00:00");

        var board = shipping.board();

        assertThat(board.due()).extracting(OrderService.OrderView::orderId).containsExactlyInAnyOrder(affected, unaffected);
        assertThat(board.affectedOrderIds()).containsExactly(affected);
    }

    @Test
    void 不足がなければ_影響を受ける受注はなく_不足の本数は0() {
        stockUp(10);
        place("k1");
        now("2026-06-09T10:00:00");

        var board = shipping.board();

        assertThat(board.affectedOrderIds()).isEmpty();
        assertThat(board.needs()).singleElement().satisfies(n -> assertThat(n.shortfall()).isZero());
        assertThat(board.shippedCount()).isZero();
    }

    @Test
    void 出荷日が過ぎて受注済のままの受注は_出荷漏れとして別に返す() {
        stockUp(10);
        long orderId = place("k1");
        now("2026-06-10T09:00:00");

        var board = shipping.board();

        assertThat(board.due()).isEmpty();
        assertThat(board.overdue()).extracting(OrderService.OrderView::orderId).containsExactly(orderId);
        // 出荷漏れの受注も、今日出すなら花材が要る。必要な花材の合計に含める
        assertThat(board.needs()).singleElement().satisfies(n -> assertThat(n.required()).isPositive());
    }

    @Test
    void 出荷対象がなければ空を返す() {
        now("2026-06-09T10:00:00");

        var board = shipping.board();

        assertThat(board.due()).isEmpty();
        assertThat(board.overdue()).isEmpty();
        assertThat(board.needs()).isEmpty();
    }
}
