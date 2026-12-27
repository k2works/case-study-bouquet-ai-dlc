package com.example.bouquet.datechange.application;

import com.example.bouquet.catalog.application.CatalogService;
import com.example.bouquet.catalog.domain.model.item.ItemId;
import com.example.bouquet.catalog.domain.model.product.CompositionLine;
import com.example.bouquet.customer.application.CustomerService;
import com.example.bouquet.datechange.application.DateChangeService.DateChangeViolation;
import com.example.bouquet.datechange.application.DateChangeService.DecisionResult;
import com.example.bouquet.datechange.application.DateChangeService.RequestView;
import com.example.bouquet.order.application.OrderService;
import com.example.bouquet.order.application.OrderService.PlaceCommand;
import com.example.bouquet.order.application.OrderService.PlaceResult;
import com.example.bouquet.procurement.application.ProcurementService;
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
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 届け日の変更の契約の結合テスト（H2）。実際の注文・在庫・カタログ・得意先と、同じトランザクションで確かめる。 */
@SpringBootTest
@Transactional
class DateChangeServiceTest {

    @MockitoBean
    Clock clock;
    @Autowired
    DateChangeService changes;
    @Autowired
    OrderService orders;
    @Autowired
    CatalogService catalog;
    @Autowired
    ProcurementService procurement;
    @Autowired
    CustomerService customers;
    @Autowired
    JdbcTemplate jdbc;

    private long roseId;
    private long productId;
    private long customerId;
    private long otherCustomerId;

    private static LocalDate d(int day) {
        return LocalDate.of(2026, 6, day);
    }

    private void now(String tokyoLocal) {
        Instant instant = LocalDateTime.parse(tokyoLocal).atZone(ZoneId.of("Asia/Tokyo")).toInstant();
        org.mockito.Mockito.when(clock.instant()).thenReturn(instant);
        org.mockito.Mockito.when(clock.getZone()).thenReturn(ZoneId.of("Asia/Tokyo"));
    }

    @BeforeEach
    void setUp() {
        now("2026-06-01T10:00:00");
        long supplierId = catalog.registerSupplier("変更試験の花市場", null).id().value();
        roseId = catalog.registerItem("変更試験のバラ", 7, 1, 1, supplierId).id().value();
        productId = catalog.registerProduct("変更試験の花束", 5000, List.of(new CompositionLine(new ItemId(roseId), 3)))
                .id().value();
        customerId = customers.register("花子", "chg-hana", "correct-horse-1", null);
        otherCustomerId = customers.register("美智", "chg-michi", "correct-horse-1", null);
        long purchaseOrderId = procurement.place(roseId, catalog.findItemInfo(roseId).orElseThrow().supplierId(),
                10, d(2)).id().value();
        now("2026-06-02T09:00:00");
        procurement.receive(purchaseOrderId, d(2), 10, null);
        now("2026-06-02T10:00:00");
    }

    /** 今日（6/2）に、届け日 6/10 の注文を入れる。 */
    private long placedOrder(String key) {
        return ((PlaceResult.Placed) orders.place(new PlaceCommand(customerId, key, productId, "山田花子",
                "東京都千代田区 1-1", "03-0000-0000", d(10), "おめでとう"))).orderId();
    }

    private long placedAt(String key, int deliveryDay) {
        return ((PlaceResult.Placed) orders.place(new PlaceCommand(customerId, key, productId, "山田花子",
                "東京都千代田区 1-1", "03-0000-0000", d(deliveryDay), null))).orderId();
    }

    private LocalDate reservedShipDate(long orderId) {
        return jdbc.queryForObject("SELECT ship_date FROM stk_reservation WHERE order_id = ?", LocalDate.class,
                orderId);
    }

    private static void assertViolation(Runnable call, String field) {
        assertThatThrownBy(call::run).isInstanceOf(DateChangeViolation.class)
                .satisfies(e -> assertThat(((DateChangeViolation) e).field()).isEqualTo(field));
    }

    @Test
    void 申し込むと申込中になり_受注と確保は変わらない() {
        long orderId = placedOrder("r1");

        long requestId = changes.request(customerId, orderId, d(12));

        RequestView view = changes.findRequest(requestId).orElseThrow();
        assertThat(view.statusLabel()).isEqualTo("申込中");
        assertThat(view.orderId()).isEqualTo(orderId);
        assertThat(view.currentDeliveryDate()).isEqualTo(d(10));
        assertThat(view.requestedDeliveryDate()).isEqualTo(d(12));
        assertThat(view.customerName()).isEqualTo("花子");
        assertThat(view.productName()).isEqualTo("変更試験の花束");
        assertThat(orders.findById(orderId).orElseThrow().deliveryDate()).isEqualTo(d(10));
        assertThat(reservedShipDate(orderId)).isEqualTo(d(9));
        assertThat(changes.openRequests()).extracting(RequestView::requestId).contains(requestId);
    }

    @Test
    void 他の得意先の受注には申し込めない() {
        long orderId = placedOrder("r2");

        assertViolation(() -> changes.request(otherCustomerId, orderId, d(12)), "orderId");
    }

    @Test
    void 申込中のある受注には_重ねて申し込めない() {
        long orderId = placedOrder("r3");
        changes.request(customerId, orderId, d(12));

        assertThatThrownBy(() -> changes.request(customerId, orderId, d(14)))
                .isInstanceOf(DateChangeViolation.class)
                .satisfies(e -> {
                    assertThat(((DateChangeViolation) e).field()).isEqualTo("orderId");
                    assertThat(e.getMessage()).contains("申込中");
                });
    }

    @Test
    void 変更回数が3回の受注には申し込めない() {
        long orderId = placedOrder("r4");
        jdbc.update("UPDATE ord_order SET change_count = 3 WHERE order_id = ?", orderId);

        assertViolation(() -> changes.request(customerId, orderId, d(12)), "changeCount");
    }

    @Test
    void 元の出荷日が今日なら期限を過ぎていて申し込めない() {
        long orderId = placedOrder("r5");
        now("2026-06-09T09:00:00");

        assertViolation(() -> changes.request(customerId, orderId, d(12)), "shipDate");
    }

    @Test
    void 新しい届け日が元と同じなら申し込めない() {
        long orderId = placedOrder("r6");

        assertViolation(() -> changes.request(customerId, orderId, d(10)), "deliveryDate");
    }

    @Test
    void 出荷済の受注には申し込めない() {
        long orderId = placedOrder("r7");
        jdbc.update("UPDATE ord_order SET status = 'SHIPPED' WHERE order_id = ?", orderId);

        assertViolation(() -> changes.request(customerId, orderId, d(12)), "status");
    }

    @Test
    void 確定すると_届け日と出荷日と確保が移り_変更回数が1増え_申込は確定になる() {
        long orderId = placedOrder("c1");
        // 品質維持 7 日のロット（入荷 6/2）は、出荷日 6/9 まで使える。届け日を早める（6/10 → 6/9）
        long requestId = changes.request(customerId, orderId, d(9));

        DecisionResult result = changes.confirm(requestId, "staff-1");

        assertThat(result).isInstanceOf(DecisionResult.Confirmed.class);
        OrderService.OrderView order = orders.findById(orderId).orElseThrow();
        assertThat(order.deliveryDate()).isEqualTo(d(9));
        assertThat(order.shipDate()).isEqualTo(d(8));
        assertThat(order.changeCount()).isEqualTo(1);
        assertThat(reservedShipDate(orderId)).isEqualTo(d(8));
        RequestView view = changes.findRequest(requestId).orElseThrow();
        assertThat(view.statusLabel()).isEqualTo("確定");
        assertThat(view.decidedAt()).isNotNull();
        assertThat(changes.openRequests()).extracting(RequestView::requestId).doesNotContain(requestId);
    }

    @Test
    void 在庫が足りなくなる日へは確定できず_申込は不可になり_受注と確保は変わらない() {
        long orderId = placedOrder("c2");
        // 品質維持 7 日のロット（入荷 6/2）は、出荷日 6/10 から使えない（境界）
        long requestId = changes.request(customerId, orderId, d(11));

        DecisionResult result = changes.confirm(requestId, "staff-1");

        assertThat(result).isInstanceOf(DecisionResult.ShortOfStock.class);
        DecisionResult.ShortOfStock shortage = (DecisionResult.ShortOfStock) result;
        assertThat(shortage.itemName()).isEqualTo("変更試験のバラ");
        assertThat(shortage.firstShortageDate()).isEqualTo(d(10));
        OrderService.OrderView order = orders.findById(orderId).orElseThrow();
        assertThat(order.deliveryDate()).isEqualTo(d(10));
        assertThat(order.changeCount()).isZero();
        assertThat(reservedShipDate(orderId)).isEqualTo(d(9));
        assertThat(changes.findRequest(requestId).orElseThrow().statusLabel()).isEqualTo("不可");
    }

    @Test
    void 不可にすると_申込は不可になり_変更回数は増えず_受注は変わらない() {
        long orderId = placedOrder("j1");
        long requestId = changes.request(customerId, orderId, d(12));

        DecisionResult result = changes.reject(requestId, "staff-1");

        assertThat(result).isInstanceOf(DecisionResult.Rejected.class);
        assertThat(changes.findRequest(requestId).orElseThrow().statusLabel()).isEqualTo("不可");
        OrderService.OrderView order = orders.findById(orderId).orElseThrow();
        assertThat(order.deliveryDate()).isEqualTo(d(10));
        assertThat(order.changeCount()).isZero();
        assertThat(reservedShipDate(orderId)).isEqualTo(d(9));
    }

    @Test
    void 判断済みの申込は_もう一度確定も不可にもできず_判断済みを返す() {
        long orderId = placedOrder("a1");
        long requestId = changes.request(customerId, orderId, d(9));
        changes.confirm(requestId, "staff-1");

        assertThat(changes.confirm(requestId, "staff-2")).isInstanceOf(DecisionResult.AlreadyDecided.class);
        assertThat(changes.reject(requestId, "staff-2")).isInstanceOf(DecisionResult.AlreadyDecided.class);
        assertThat(orders.findById(orderId).orElseThrow().changeCount()).isEqualTo(1);
    }

    @Test
    void 判断のあとは_新しく申し込める() {
        long orderId = placedOrder("n1");
        changes.reject(changes.request(customerId, orderId, d(12)), "staff-1");

        long second = changes.request(customerId, orderId, d(14));

        assertThat(changes.findRequest(second).orElseThrow().statusLabel()).isEqualTo("申込中");
    }

    @Test
    void 存在しない申込の判断は_違反になる() {
        assertViolation(() -> changes.confirm(999_999L, "staff-1"), "requestId");
        assertViolation(() -> changes.reject(999_999L, "staff-1"), "requestId");
    }

    @Test
    void 確定の前に受注が出荷済になっていたら_確定できず_期限切れとして不可で閉じる() {
        long orderId = placedOrder("s1");
        long requestId = changes.request(customerId, orderId, d(12));
        jdbc.update("UPDATE ord_order SET status = 'SHIPPED' WHERE order_id = ?", orderId);

        assertThat(changes.confirm(requestId, "staff-1")).isInstanceOf(DecisionResult.Expired.class);
        assertThat(changes.findRequest(requestId).orElseThrow().statusLabel()).isEqualTo("不可");
    }

    @Test
    void 受注の最新の申込を読める() {
        long orderId = placedOrder("l1");
        assertThat(changes.latestFor(customerId, orderId)).isEmpty();
        long requestId = changes.request(customerId, orderId, d(12));

        assertThat(changes.latestFor(customerId, orderId)).get().extracting(RequestView::requestId)
                .isEqualTo(requestId);
        assertThat(changes.latestFor(otherCustomerId, orderId)).isEmpty();
    }

    @Test
    void 申し込めない理由は_申し込めるなら空_申込中_回数の上限_他人の受注で示される() {
        // 同じトランザクション内の MyBatis の一次キャッシュを避けるため、シナリオごとに別の受注を使う
        long free = placedOrder("o1");
        assertThat(changes.obstacle(customerId, free)).isEmpty();
        assertThat(changes.obstacle(otherCustomerId, free)).get().asString().contains("見つかりません");

        long maxed = placedOrder("o2");
        jdbc.update("UPDATE ord_order SET change_count = 3 WHERE order_id = ?", maxed);
        assertThat(changes.obstacle(customerId, maxed)).get().asString().contains("3 回");

        long open = placedOrder("o3");
        changes.request(customerId, open, d(12));
        assertThat(changes.obstacle(customerId, open)).get().asString().contains("申込中");
    }

    @Test
    void 判断用の情報は_新しい出荷日を含む前後の在庫推移と必要数量を示し_足りれば確定できる() {
        long orderId = placedOrder("v1");
        long requestId = changes.request(customerId, orderId, d(9));

        DateChangeService.DecisionView view = changes.decisionView(requestId).orElseThrow();

        assertThat(view.request().requestId()).isEqualTo(requestId);
        assertThat(view.newShipDate()).isEqualTo(d(8));
        assertThat(view.canConfirm()).isTrue();
        assertThat(view.shortageItemName()).isNull();
        assertThat(view.items()).singleElement().satisfies(item -> {
            assertThat(item.itemName()).isEqualTo("変更試験のバラ");
            assertThat(item.required()).isEqualTo(3);
            // 元の受注の確保を除いた値（10 本のロットがそのまま見える）
            assertThat(item.days()).filteredOn(day -> day.date().equals(d(8))).singleElement()
                    .satisfies(day -> assertThat(day.projectedQuantity()).isEqualTo(10));
            assertThat(item.days().getFirst().date()).isEqualTo(d(2));
            assertThat(item.days().getLast().date()).isEqualTo(d(15));
        });
    }

    @Test
    void 判断用の情報は_足りなくなる日を示し_確定できないと示す() {
        long orderId = placedOrder("v2");
        long requestId = changes.request(customerId, orderId, d(11));

        DateChangeService.DecisionView view = changes.decisionView(requestId).orElseThrow();

        assertThat(view.canConfirm()).isFalse();
        assertThat(view.shortageItemName()).isEqualTo("変更試験のバラ");
        assertThat(view.firstShortageDate()).isEqualTo(d(10));
        assertThat(view.items().getFirst().days()).filteredOn(day -> day.date().equals(d(10))).singleElement()
                .satisfies(day -> assertThat(day.shortage()).isTrue());
    }

    @Test
    void 判断済みの申込は_確定できないと示し_存在しない申込は空() {
        long orderId = placedOrder("v3");
        long requestId = changes.request(customerId, orderId, d(9));
        changes.reject(requestId, "staff-1");

        assertThat(changes.decisionView(requestId).orElseThrow().canConfirm()).isFalse();
        assertThat(changes.decisionView(999_999L)).isEmpty();
    }

    @Test
    void 受注ごとの最新の申込の状態と_申込中の受注の一覧を読める() {
        long none = 987_654L; // 申込のない受注（在庫を使わない）
        long open = placedOrder("s1");
        long confirmed = placedOrder("s2");
        long rejected = placedOrder("s3");
        changes.request(customerId, open, d(12));
        changes.confirm(changes.request(customerId, confirmed, d(9)), "staff-1");
        changes.reject(changes.request(customerId, rejected, d(9)), "staff-1");

        assertThat(changes.statusOf(none)).isEmpty();
        assertThat(changes.statusOf(open)).get().satisfies(s -> {
            assertThat(s.statusLabel()).isEqualTo("申込中");
            assertThat(s.open()).isTrue();
            assertThat(s.requestedDeliveryDate()).isEqualTo(d(12));
        });
        assertThat(changes.statusOf(confirmed)).get().extracting(DateChangeService.StatusView::statusLabel)
                .isEqualTo("確定");
        assertThat(changes.statusOf(rejected)).get().extracting(DateChangeService.StatusView::statusLabel)
                .isEqualTo("不可");
        assertThat(changes.openOrderIds()).contains(open).doesNotContain(none, confirmed, rejected);
    }

    // --- 期限切れの申込の自動クローズ（Bolt 8。元の出荷日の当日以降は確定できない） ---

    @Test
    void 出荷日の前日までは_申込は期限内で_閉じられない() {
        long orderId = placedOrder("x1");
        long requestId = changes.request(customerId, orderId, d(12));
        now("2026-06-08T23:00:00");

        assertThat(changes.closeExpired()).isEmpty();

        assertThat(changes.findRequest(requestId).orElseThrow().statusLabel()).isEqualTo("申込中");
    }

    @Test
    void 出荷日の当日になると_判断されなかった申込は不可で閉じられ_受注と確保は変わらない() {
        long orderId = placedOrder("x2");
        long requestId = changes.request(customerId, orderId, d(12));
        now("2026-06-09T08:00:00");

        assertThat(changes.closeExpired()).extracting(RequestView::requestId).containsExactly(requestId);

        RequestView view = changes.findRequest(requestId).orElseThrow();
        assertThat(view.statusLabel()).isEqualTo("不可");
        assertThat(view.open()).isFalse();
        assertThat(orders.findById(orderId).orElseThrow().deliveryDate()).isEqualTo(d(10));
        assertThat(orders.findById(orderId).orElseThrow().changeCount()).isZero();
        assertThat(reservedShipDate(orderId)).isEqualTo(d(9));
        assertThat(changes.openRequests()).extracting(RequestView::requestId).doesNotContain(requestId);
        // 閉じたあとは、新しい申込をする道が（期限が過ぎているので）理由つきで閉ざされる
        assertThat(changes.obstacle(customerId, orderId)).isPresent();
    }

    @Test
    void 出荷済になった受注の申込も_閉じられる() {
        long orderId = placedOrder("x3");
        long requestId = changes.request(customerId, orderId, d(12));
        jdbc.update("UPDATE ord_order SET status = 'SHIPPED' WHERE order_id = ?", orderId);

        assertThat(changes.closeExpired()).hasSize(1);

        assertThat(changes.findRequest(requestId).orElseThrow().statusLabel()).isEqualTo("不可");
    }

    @Test
    void 期限を過ぎた申込を確定しようとすると_期限切れとして不可になる() {
        long orderId = placedOrder("x4");
        long requestId = changes.request(customerId, orderId, d(12));
        now("2026-06-09T08:00:00");

        DecisionResult result = changes.confirm(requestId, "staff-1");

        assertThat(result).isInstanceOf(DecisionResult.Expired.class);
        assertThat(changes.findRequest(requestId).orElseThrow().statusLabel()).isEqualTo("不可");
        assertThat(orders.findById(orderId).orElseThrow().deliveryDate()).isEqualTo(d(10));
        assertThat(orders.findById(orderId).orElseThrow().changeCount()).isZero();
        assertThat(reservedShipDate(orderId)).isEqualTo(d(9));
    }

    @Test
    void 判断の画面には_得意先の連絡先が出る() {
        long contactCustomer = customers.register("連絡花子", "chg-contact", "correct-horse-1", "090-1234-5678");
        long orderId = ((PlaceResult.Placed) orders.place(new PlaceCommand(contactCustomer, "x5", productId, "山田花子",
                "東京都千代田区 1-1", "03-0000-0000", d(10), null))).orderId();
        long requestId = changes.request(contactCustomer, orderId, d(12));

        assertThat(changes.decisionView(requestId).orElseThrow().customerContact()).isEqualTo("090-1234-5678");
        assertThat(changes.openRequestIdOf(orderId)).contains(requestId);
        assertThat(changes.openRequestIdOf(orderId + 9999)).isEmpty();
    }

    @Test
    void 希望の出荷日がすでに過去になった申込は_判断の画面を開いても落ちず_期限切れで閉じられる() {
        // 元の届け日 6/8（出荷日 6/7 は未来）を、6/4 に早める申込。6/5 になると、希望の出荷日 6/3 は過去
        long orderId = ((PlaceResult.Placed) orders.place(new PlaceCommand(customerId, "x6", productId, "山田花子",
                "東京都千代田区 1-1", "03-0000-0000", d(8), null))).orderId();
        long requestId = changes.request(customerId, orderId, d(4));
        now("2026-06-05T09:00:00");

        assertThat(changes.closeExpired()).extracting(RequestView::requestId).containsExactly(requestId);

        assertThat(changes.decisionView(requestId).orElseThrow().request().statusLabel()).isEqualTo("不可");
        assertThat(orders.findById(orderId).orElseThrow().deliveryDate()).isEqualTo(d(8));
    }

    @Test
    void 期限切れの申込を不可にしても_不可で終わり_受注と確保は変わらない() {
        long orderId = placedOrder("x7");
        long requestId = changes.request(customerId, orderId, d(12));
        now("2026-06-09T08:00:00");

        assertThat(changes.reject(requestId, "staff-1")).isInstanceOf(DecisionResult.Rejected.class);

        assertThat(changes.findRequest(requestId).orElseThrow().statusLabel()).isEqualTo("不可");
        assertThat(orders.findById(orderId).orElseThrow().deliveryDate()).isEqualTo(d(10));
        assertThat(reservedShipDate(orderId)).isEqualTo(d(9));
    }

    @Test
    void 期限切れと期限内が混ざっていても_期限切れだけを閉じる() {
        long late1 = placedAt("x8", 5);
        long late2 = placedAt("x9", 5);
        long fresh = placedAt("x10", 9);
        long r1 = changes.request(customerId, late1, d(7));
        long r2 = changes.request(customerId, late2, d(8));
        long r3 = changes.request(customerId, fresh, d(10));
        now("2026-06-07T08:00:00");

        assertThat(changes.closeExpired()).extracting(RequestView::requestId).containsExactlyInAnyOrder(r1, r2);

        assertThat(changes.findRequest(r3).orElseThrow().statusLabel()).isEqualTo("申込中");
    }

    @Test
    void 判断の画面の文字列表現には_連絡先を出さない() {
        long contactCustomer = customers.register("連絡花子", "chg-contact2", "correct-horse-1", "090-9999-8888");
        long orderId = ((PlaceResult.Placed) orders.place(new PlaceCommand(contactCustomer, "x11", productId,
                "山田花子", "東京都千代田区 1-1", "03-0000-0000", d(10), null))).orderId();
        long requestId = changes.request(contactCustomer, orderId, d(12));

        assertThat(changes.decisionView(requestId).orElseThrow().toString()).doesNotContain("090-9999-8888");
    }

    @Test
    void 期限を過ぎた申込中の申込は_閉じる前でも_状態の読み取りで期限切れと分かる() {
        long orderId = placedOrder("x12");
        changes.request(customerId, orderId, d(12));
        assertThat(changes.statusOf(orderId).orElseThrow().expired()).isFalse();
        now("2026-06-09T08:00:00");

        DateChangeService.StatusView status = changes.statusOf(orderId).orElseThrow();

        assertThat(status.expired()).isTrue();
        assertThat(status.open()).isTrue();
        // 読んだだけでは、状態を書き換えない
        assertThat(changes.openRequests()).hasSize(1);
    }

    @Test
    void 判断済みの申込は_期限を過ぎても_期限切れとは示さない() {
        long orderId = placedOrder("x13");
        long requestId = changes.request(customerId, orderId, d(12));
        changes.reject(requestId, "staff-1");
        now("2026-06-09T08:00:00");

        assertThat(changes.statusOf(orderId).orElseThrow().expired()).isFalse();
    }

    @Test
    void 希望の届け日が過ぎた申込と_出荷済の受注の申込も_期限切れと分かる() {
        long early = placedAt("x14", 8);
        changes.request(customerId, early, d(4));
        long shipped = placedOrder("x15");
        changes.request(customerId, shipped, d(12));
        jdbc.update("UPDATE ord_order SET status = 'SHIPPED' WHERE order_id = ?", shipped);
        now("2026-06-05T09:00:00");

        assertThat(changes.statusOf(early).orElseThrow().expired()).isTrue();
        assertThat(changes.statusOf(shipped).orElseThrow().expired()).isTrue();
        assertThat(changes.obstacle(customerId, early)).get().asString().contains("期限を過ぎています");
    }
}
