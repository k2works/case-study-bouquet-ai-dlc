package com.example.bouquet.order.application;

import com.example.bouquet.catalog.application.CatalogService;
import com.example.bouquet.catalog.domain.model.item.ItemId;
import com.example.bouquet.catalog.domain.model.product.CompositionLine;
import com.example.bouquet.customer.application.CustomerService;
import com.example.bouquet.order.application.OrderService.OrderViolation;
import com.example.bouquet.order.application.OrderService.PlaceCommand;
import com.example.bouquet.order.application.OrderService.PlaceResult;
import com.example.bouquet.order.domain.model.order.OrderSearch;
import com.example.bouquet.order.domain.model.order.OrderStatus;
import com.example.bouquet.procurement.application.ProcurementService;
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
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 注文の受付の結合テスト（H2）。実際の在庫・カタログ・得意先と、同じトランザクションで確かめる。 */
@SpringBootTest
@Transactional
class OrderServiceTest {

    @MockitoBean
    Clock clock;
    @Autowired
    OrderService orders;
    @Autowired
    StockService stock;
    @Autowired
    CatalogService catalog;
    @Autowired
    org.springframework.jdbc.core.JdbcTemplate jdbc;
    @Autowired
    ProcurementService procurement;
    @Autowired
    CustomerService customers;

    private long roseId;
    private long productId;
    private long customerId;
    private long otherCustomerId;

    private static LocalDate d(int day) {
        return LocalDate.of(2026, 6, day);
    }

    /** 東京の時刻で指定する。 */
    private void now(String tokyoLocal) {
        Instant instant = java.time.LocalDateTime.parse(tokyoLocal).atZone(ZoneId.of("Asia/Tokyo")).toInstant();
        org.mockito.Mockito.when(clock.instant()).thenReturn(instant);
        org.mockito.Mockito.when(clock.getZone()).thenReturn(ZoneId.of("Asia/Tokyo"));
    }

    @BeforeEach
    void setUp() {
        now("2026-06-01T10:00:00");
        long supplierId = catalog.registerSupplier("注文試験の花市場", null).id().value();
        roseId = catalog.registerItem("注文試験のバラ", 7, 1, 1, supplierId).id().value();
        productId = catalog.registerProduct("注文試験の花束", 5000, List.of(new CompositionLine(new ItemId(roseId), 3)))
                .id().value();
        customerId = customers.register("花子", "order-hana", "correct-horse-1", null);
        otherCustomerId = customers.register("美智", "order-michi", "correct-horse-1", null);
    }

    /** 今日（6/1）入荷のロットを作る。 */
    private void stockUp(int quantity) {
        long purchaseOrderId = procurement.place(roseId, catalog.findItemInfo(roseId).orElseThrow().supplierId(),
                quantity, d(2)).id().value();
        now("2026-06-02T09:00:00");
        procurement.receive(purchaseOrderId, d(2), quantity, null);
        now("2026-06-02T10:00:00");
    }

    private PlaceCommand command(String key, long customer, LocalDate delivery) {
        return new PlaceCommand(customer, key, productId, "山田花子", "東京都千代田区 1-1", "03-0000-0000", delivery,
                "おめでとう");
    }

    @Test
    void 足りるなら受け付けられ_受注済で登録され_出庫予定に反映される() {
        stockUp(10);

        PlaceResult result = orders.place(command("k1", customerId, d(10)));

        assertThat(result).isInstanceOf(PlaceResult.Placed.class);
        long orderId = ((PlaceResult.Placed) result).orderId();
        OrderService.OrderView view = orders.findById(orderId).orElseThrow();
        assertThat(view.statusLabel()).isEqualTo("受注済");
        assertThat(view.deliveryDate()).isEqualTo(d(10));
        assertThat(view.shipDate()).isEqualTo(d(9));
        assertThat(view.productName()).isEqualTo("注文試験の花束");
        assertThat(view.price()).isEqualTo(5000);
        assertThat(view.customerName()).isEqualTo("花子");
        assertThat(view.lines()).singleElement().satisfies(line -> {
            assertThat(line.itemId()).isEqualTo(roseId);
            assertThat(line.quantity()).isEqualTo(3);
            assertThat(line.itemName()).isEqualTo("注文試験のバラ");
        });
        assertThat(stock.projection(roseId, d(9), d(9)).day(d(9)).reservedQuantity()).isEqualTo(3);
    }

    @Test
    void 足りなければ受け付けず_受注も確保も残らない() {
        stockUp(2);

        PlaceResult result = orders.place(command("k1", customerId, d(10)));

        assertThat(result).isInstanceOf(PlaceResult.Rejected.class);
        PlaceResult.Rejected rejected = (PlaceResult.Rejected) result;
        assertThat(rejected.itemName()).isEqualTo("注文試験のバラ");
        assertThat(rejected.firstShortageDate()).isEqualTo(d(9));
        assertThat(orders.listAll()).isEmpty();
        assertThat(stock.projection(roseId, d(9), d(9)).day(d(9)).reservedQuantity()).isZero();
    }

    @Test
    void ちょうど尽きる注文は受け付けられ_次の注文は拒否される() {
        stockUp(3);

        assertThat(orders.place(command("k1", customerId, d(10)))).isInstanceOf(PlaceResult.Placed.class);
        assertThat(orders.place(command("k2", otherCustomerId, d(10)))).isInstanceOf(PlaceResult.Rejected.class);
        assertThat(orders.listAll()).hasSize(1);
    }

    @Test
    void 同じ注文キーの二重の確定は_受注も確保も1件だけ() {
        stockUp(10);

        PlaceResult first = orders.place(command("k1", customerId, d(10)));
        PlaceResult second = orders.place(command("k1", customerId, d(10)));

        assertThat(((PlaceResult.Placed) first).duplicate()).isFalse();
        assertThat(((PlaceResult.Placed) second).duplicate()).isTrue();
        assertThat(((PlaceResult.Placed) second).orderId()).isEqualTo(((PlaceResult.Placed) first).orderId());
        assertThat(orders.listAll()).hasSize(1);
        assertThat(stock.projection(roseId, d(9), d(9)).day(d(9)).reservedQuantity()).isEqualTo(3);
    }

    @Test
    void 他の得意先の注文キーは使えない() {
        stockUp(10);
        orders.place(command("k1", customerId, d(10)));

        assertThatThrownBy(() -> orders.place(command("k1", otherCustomerId, d(10))))
                .isInstanceOf(OrderViolation.class).extracting("field").isEqualTo("orderKey");
    }

    @Test
    void 届け先の不備は項目名つきで返り_確保も受注も残らない() {
        stockUp(10);
        PlaceCommand bad = new PlaceCommand(customerId, "k1", productId, "山田花子", " ", "03-0000-0000", d(10), null);

        assertThatThrownBy(() -> orders.place(bad)).isInstanceOf(OrderViolation.class)
                .extracting("field").isEqualTo("destinationAddress");
        assertThat(orders.listAll()).isEmpty();
        assertThat(stock.projection(roseId, d(9), d(9)).day(d(9)).reservedQuantity()).isZero();
    }

    @Test
    void 登録されていない商品は注文できない() {
        PlaceCommand bad = new PlaceCommand(customerId, "k1", 987654L, "山田花子", "住所", "03", d(10), null);
        assertThatThrownBy(() -> orders.place(bad)).isInstanceOf(OrderViolation.class)
                .extracting("field").isEqualTo("productId");
    }

    @Test
    void 締め時刻の前は翌日届けを受け付け_後は受け付けない() {
        stockUp(10);
        now("2026-06-02T11:59:00");
        assertThat(orders.place(command("k1", customerId, d(3)))).isInstanceOf(PlaceResult.Placed.class);

        now("2026-06-02T12:00:00");
        assertThatThrownBy(() -> orders.place(command("k2", customerId, d(3)))).isInstanceOf(OrderViolation.class)
                .extracting("field").isEqualTo("deliveryDate");
        assertThat(orders.listAll()).hasSize(1);
    }

    @Test
    void 注文の受付後に商品の構成が変わっても_受注の構成は変わらない() {
        stockUp(10);
        long orderId = ((PlaceResult.Placed) orders.place(command("k1", customerId, d(10)))).orderId();

        // 商品の構成を変える（数量 3 → 5）。商品の更新の契約はまだないため、表を直接書き換える
        jdbc.update("UPDATE cat_product_composition SET quantity = 5 WHERE product_id = ?", productId);
        assertThat(catalog.findProductInfo(productId).orElseThrow().lines())
                .extracting(CatalogService.ProductLine::quantity).containsExactly(5);

        assertThat(orders.findById(orderId).orElseThrow().lines()).extracting(OrderService.LineView::quantity)
                .containsExactly(3);
    }

    @Test
    void 一覧は届け日の昇順で_得意先の一覧は自分の注文だけ() {
        stockUp(30);
        // 入荷日 6/2 + 品質維持 7 日。期限内の届け日にする
        orders.place(command("k1", customerId, d(7)));
        orders.place(command("k2", otherCustomerId, d(5)));
        orders.place(command("k3", customerId, d(6)));

        assertThat(orders.listAll()).extracting(OrderService.OrderView::deliveryDate)
                .containsExactly(d(5), d(6), d(7));
        assertThat(orders.listByCustomer(customerId)).extracting(OrderService.OrderView::deliveryDate)
                .containsExactlyInAnyOrder(d(6), d(7));
        assertThat(orders.listByCustomer(otherCustomerId)).hasSize(1);
    }

    @Test
    void 他人の注文は得意先の詳細として引けない() {
        stockUp(10);
        long orderId = ((PlaceResult.Placed) orders.place(command("k1", otherCustomerId, d(10)))).orderId();

        assertThat(orders.findForCustomer(customerId, orderId)).isEmpty();
        assertThat(orders.findForCustomer(otherCustomerId, orderId)).isPresent();
        assertThat(orders.findForCustomer(customerId, 987654L)).isEmpty();
    }

    @Test
    void 受注がなければ一覧は空() {
        assertThat(orders.listAll()).isEmpty();
        assertThat(orders.listByCustomer(customerId)).isEmpty();
    }

    private long placedOrderId() {
        stockUp(10);
        return ((PlaceResult.Placed) orders.place(command("ship-key", customerId, d(10)))).orderId();
    }

    @Test
    void 出荷日の当日に出荷済にでき_構成の単品を返す() {
        long orderId = placedOrderId();
        now("2026-06-09T10:00:00");

        var result = orders.markShipped(orderId);

        assertThat(result).isEqualTo(new OrderService.ShipResult.Shipped(List.of(roseId), d(9)));
        assertThat(orders.findById(orderId)).get().extracting(OrderService.OrderView::statusLabel).isEqualTo("出荷済");
    }

    @Test
    void すでに出荷済なら冪等な結果を返し_何も変えない() {
        long orderId = placedOrderId();
        now("2026-06-09T10:00:00");
        orders.markShipped(orderId);

        assertThat(orders.markShipped(orderId)).isInstanceOf(OrderService.ShipResult.AlreadyShipped.class);
    }

    @Test
    void 出荷日が今日より後なら出荷済にできない() {
        long orderId = placedOrderId();   // 今日は 06-02、出荷日は 06-09

        assertThatThrownBy(() -> orders.markShipped(orderId)).isInstanceOf(OrderViolation.class)
                .hasMessageContaining("出荷日");
        assertThat(orders.findById(orderId)).get().extracting(OrderService.OrderView::statusLabel).isEqualTo("受注済");
    }

    @Test
    void 出荷日が過ぎた受注済は救済として出荷済にできる() {
        long orderId = placedOrderId();
        now("2026-06-12T10:00:00");

        assertThat(orders.markShipped(orderId)).isInstanceOf(OrderService.ShipResult.Shipped.class);
    }

    @Test
    void 受注がなければ出荷済にできない() {
        assertThatThrownBy(() -> orders.markShipped(999_999L)).isInstanceOf(OrderViolation.class);
    }

    @Test
    void 出荷対象は出荷日が今日以前の受注済だけを返す() {
        long orderId = placedOrderId();
        now("2026-06-09T10:00:00");

        assertThat(orders.shippableUpTo(d(9))).extracting(OrderService.OrderView::orderId).containsExactly(orderId);
        assertThat(orders.shippableUpTo(d(8))).isEmpty();
        orders.markShipped(orderId);
        assertThat(orders.shippableUpTo(d(9))).isEmpty();
    }

    @Test
    void 出荷できるかの検査は_受注を変えずに_構成の単品と出荷日を返す() {
        long orderId = placedOrderId();
        now("2026-06-09T10:00:00");

        var check = orders.checkShippable(orderId);

        assertThat(check).isEqualTo(new OrderService.ShipResult.Shipped(List.of(roseId), d(9)));
        assertThat(orders.findById(orderId)).get().extracting(OrderService.OrderView::statusLabel).isEqualTo("受注済");
    }

    @Test
    void 出荷できるかの検査は_すでに出荷済ならその結果を返し_未来の出荷日は拒否する() {
        long orderId = placedOrderId();
        assertThatThrownBy(() -> orders.checkShippable(orderId)).isInstanceOf(OrderViolation.class);
        now("2026-06-09T10:00:00");
        orders.markShipped(orderId);

        assertThat(orders.checkShippable(orderId)).isInstanceOf(OrderService.ShipResult.AlreadyShipped.class);
    }

    @Test
    void 絞り込みは_出荷日と状態を組み合わせ_届け日の昇順で返す() {
        stockUp(20);
        long first = ((PlaceResult.Placed) orders.place(command("k1", customerId, d(9)))).orderId();
        long second = ((PlaceResult.Placed) orders.place(command("k2", otherCustomerId, d(8)))).orderId();
        now("2026-06-07T10:00:00");
        orders.markShipped(second);

        assertThat(orders.search(OrderSearch.none())).extracting(OrderService.OrderView::orderId)
                .containsExactly(second, first);
        assertThat(orders.search(OrderSearch.of(d(8), d(8), null, null, null)))
                .extracting(OrderService.OrderView::orderId).containsExactly(first);
        assertThat(orders.search(OrderSearch.of(null, null, null, null, OrderStatus.SHIPPED)))
                .extracting(OrderService.OrderView::orderId).containsExactly(second);
        assertThat(orders.search(OrderSearch.of(d(8), d(8), null, null, OrderStatus.SHIPPED))).isEmpty();
    }

    @Test
    void 出荷済の件数は_出荷日が指定の日の出荷済の受注だけを数える() {
        stockUp(20);
        long a = ((PlaceResult.Placed) orders.place(command("k1", customerId, d(9)))).orderId();
        orders.place(command("k2", otherCustomerId, d(9)));
        long c = ((PlaceResult.Placed) orders.place(command("k3", customerId, d(10)))).orderId();
        now("2026-06-09T10:00:00");
        orders.markShipped(a);

        assertThat(orders.countShippedOn(d(8))).isEqualTo(1);   // 出荷日が 6/8 の出荷済は a のみ
        assertThat(orders.countShippedOn(d(9))).isZero();       // c の出荷日 6/9 は未出荷
        assertThat(c).isNotEqualTo(a);
    }

    @Test
    void 受注の詳細は_届け日の変更回数を持つ() {
        long orderId = placedOrderId();

        assertThat(orders.findById(orderId).orElseThrow().changeCount()).isZero();
    }

    // ---- Bolt 6: 注文の成立で、届け先を得意先に保存する（US-15） ----

    @Test
    void 注文が成立すると_届け先が得意先に保存される_同じ届け先は1件にまとまる() {
        stockUp(20);

        orders.place(command("d1", customerId, d(10)));
        orders.place(command("d2", customerId, d(11)));   // 同じ届け先

        assertThat(customers.destinations(customerId)).singleElement().satisfies(d -> {
            assertThat(d.name()).isEqualTo("山田花子");
            assertThat(d.address()).isEqualTo("東京都千代田区 1-1");
            assertThat(d.phone()).isEqualTo("03-0000-0000");
        });
        assertThat(customers.destinations(otherCustomerId)).isEmpty();
    }

    @Test
    void 在庫が足りず拒否された注文は_届け先を残さない() {
        // stockUp しない（在庫なし）
        PlaceResult result = orders.place(command("d3", customerId, d(10)));

        assertThat(result).isInstanceOf(PlaceResult.Rejected.class);
        assertThat(customers.destinations(customerId)).isEmpty();
    }

    @Test
    void 同じ注文キーの再送では_届け先を増やさない() {
        stockUp(10);

        orders.place(command("d4", customerId, d(10)));
        orders.place(command("d4", customerId, d(10)));   // 二重の確定（冪等）

        assertThat(customers.destinations(customerId)).hasSize(1);
    }

    // ---- 届け日の変更（US-17・18。変更の検査と、条件つきの適用）----

    private long placedOrder(String key, LocalDate delivery) {
        stockUp(30);
        return ((PlaceResult.Placed) orders.place(command(key, customerId, delivery))).orderId();
    }

    @Test
    void 届け日の変更の検査は_変更できるなら受注を変えずに現在の受注を返す() {
        long orderId = placedOrder("chg-1", d(10));

        OrderService.OrderView view = orders.checkDeliveryDateChange(customerId, orderId, d(12));

        assertThat(view.orderId()).isEqualTo(orderId);
        assertThat(view.deliveryDate()).isEqualTo(d(10));
        assertThat(orders.findById(orderId).orElseThrow().changeCount()).isZero();
    }

    @Test
    void 他の得意先の受注の届け日の変更は_見つからないものとして検査で断られる() {
        long orderId = placedOrder("chg-2", d(10));

        assertThatThrownBy(() -> orders.checkDeliveryDateChange(otherCustomerId, orderId, d(12)))
                .isInstanceOf(OrderViolation.class)
                .satisfies(e -> assertThat(((OrderViolation) e).field()).isEqualTo("orderId"));
    }

    @Test
    void 受注がなければ_検査で断られる() {
        assertThatThrownBy(() -> orders.checkDeliveryDateChange(customerId, 999_999L, d(12)))
                .isInstanceOf(OrderViolation.class)
                .satisfies(e -> assertThat(((OrderViolation) e).field()).isEqualTo("orderId"));
    }

    @Test
    void 変更回数が3回の受注は_検査で断られる() {
        long orderId = placedOrder("chg-3", d(10));
        jdbc.update("UPDATE ord_order SET change_count = 3 WHERE order_id = ?", orderId);

        assertThatThrownBy(() -> orders.checkDeliveryDateChange(customerId, orderId, d(12)))
                .isInstanceOf(OrderViolation.class)
                .satisfies(e -> assertThat(((OrderViolation) e).field()).isEqualTo("changeCount"));
    }

    @Test
    void 届け日の変更を適用すると_届け日と出荷日が新しくなり_変更回数が1増える() {
        long orderId = placedOrder("chg-4", d(10));

        orders.changeDeliveryDate(orderId, d(12));

        OrderService.OrderView view = orders.findById(orderId).orElseThrow();
        assertThat(view.deliveryDate()).isEqualTo(d(12));
        assertThat(view.shipDate()).isEqualTo(d(11));
        assertThat(view.changeCount()).isEqualTo(1);
        assertThat(view.statusLabel()).isEqualTo("受注済");
    }

    @Test
    void 出荷済の受注の届け日の変更は_適用されず変わらない() {
        long orderId = placedOrder("chg-5", d(10));
        jdbc.update("UPDATE ord_order SET status = 'SHIPPED' WHERE order_id = ?", orderId);

        assertThatThrownBy(() -> orders.changeDeliveryDate(orderId, d(12)))
                .isInstanceOf(OrderViolation.class)
                .satisfies(e -> assertThat(((OrderViolation) e).field()).isEqualTo("status"));

        OrderService.OrderView view = orders.findById(orderId).orElseThrow();
        assertThat(view.deliveryDate()).isEqualTo(d(10));
        assertThat(view.changeCount()).isZero();
    }
}
