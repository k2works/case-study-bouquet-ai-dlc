package com.example.bouquet.procurement.domain.model.purchaseorder;

import com.example.bouquet.procurement.domain.model.DomainViolation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PurchaseOrderTest {

    /** 購入単位 10、リードタイム 3 日、仕入先 7。 */
    private static final OrderTerms TERMS = new OrderTerms(10, 3, 7L);
    private static final LocalDate TODAY = LocalDate.of(2026, 6, 1);

    private static LocalDate d(int day) {
        return LocalDate.of(2026, 6, day);
    }

    private static PurchaseOrder order(int quantity, LocalDate expected) {
        return PurchaseOrder.place(1L, 7L, quantity, TODAY, expected, TERMS);
    }

    @Test
    void 発注は発注済で登録される() {
        PurchaseOrder order = order(20, d(5));

        assertThat(order.status()).isEqualTo(OrderStatus.ORDERED);
        assertThat(order.itemId()).isEqualTo(1L);
        assertThat(order.supplierId()).isEqualTo(7L);
        assertThat(order.quantity()).isEqualTo(20);
        assertThat(order.orderedDate()).isEqualTo(TODAY);
        assertThat(order.expectedDate()).isEqualTo(d(5));
        assertThat(order.arrival()).isEmpty();
        assertThat(order.id()).isNull();
    }

    @ParameterizedTest
    @CsvSource({"10", "20", "100"})
    void 購入単位の倍数なら登録できる(int quantity) {
        assertThat(order(quantity, d(5)).quantity()).isEqualTo(quantity);
    }

    @ParameterizedTest
    @CsvSource({"25", "1", "9", "11", "0", "-10"})
    void 購入単位の倍数でなければ登録できない(int quantity) {
        assertThatThrownBy(() -> order(quantity, d(5)))
                .isInstanceOfSatisfying(DomainViolation.class, e -> assertThat(e.field()).isEqualTo("quantity"))
                .hasMessageContaining("購入単位");
    }

    @Test
    void 入荷予定日が発注日とリードタイムの和ちょうどなら登録できる() {
        assertThat(order(20, d(4)).expectedDate()).isEqualTo(d(4));
    }

    @Test
    void 入荷予定日が発注日とリードタイムの和より前なら_最短の入荷予定日を示して登録できない() {
        assertThatThrownBy(() -> order(20, d(3)))
                .isInstanceOfSatisfying(DomainViolation.class, e -> assertThat(e.field()).isEqualTo("expectedDate"))
                .hasMessageContaining("2026-06-04");
    }

    @Test
    void 入荷予定日がなければ登録できない() {
        assertThatThrownBy(() -> order(20, null))
                .isInstanceOfSatisfying(DomainViolation.class, e -> assertThat(e.field()).isEqualTo("expectedDate"));
    }

    @Test
    void 仕入先は単品の仕入先に限られる() {
        assertThatThrownBy(() -> PurchaseOrder.place(1L, 8L, 20, TODAY, d(5), TERMS))
                .isInstanceOfSatisfying(DomainViolation.class, e -> assertThat(e.field()).isEqualTo("supplierId"));
    }

    @Test
    void 発注日は必須() {
        assertThatThrownBy(() -> PurchaseOrder.place(1L, 7L, 20, null, d(5), TERMS))
                .isInstanceOfSatisfying(DomainViolation.class, e -> assertThat(e.field()).isEqualTo("orderedDate"));
    }

    @Test
    void 受取数量で入荷を登録すると入荷済になり_差異は受取から発注を引いた値() {
        PurchaseOrder order = order(20, d(5));

        Arrival arrival = order.receive(d(5), 18, "傷みで 2 本欠け", d(5));

        assertThat(order.status()).isEqualTo(OrderStatus.RECEIVED);
        assertThat(order.arrival()).contains(arrival);
        assertThat(arrival.arrivalDate()).isEqualTo(d(5));
        assertThat(arrival.quantity()).isEqualTo(18);
        assertThat(arrival.difference()).isEqualTo(-2);
        assertThat(arrival.note()).isEqualTo("傷みで 2 本欠け");
    }

    @ParameterizedTest
    @CsvSource({"20, 0", "25, 5", "1, -19"})
    void 差異は受取数量から発注の数量を引いた値(int received, int difference) {
        PurchaseOrder order = order(20, d(5));

        assertThat(order.receive(d(5), received, null, d(5)).difference()).isEqualTo(difference);
    }

    @Test
    void 受取数量が0以下なら入荷を登録できず_発注済のまま() {
        PurchaseOrder order = order(20, d(5));

        assertThatThrownBy(() -> order.receive(d(5), 0, null, d(5)))
                .isInstanceOfSatisfying(DomainViolation.class, e -> assertThat(e.field()).isEqualTo("quantity"));
        assertThatThrownBy(() -> order.receive(d(5), -1, null, d(5)))
                .isInstanceOf(DomainViolation.class);
        assertThat(order.status()).isEqualTo(OrderStatus.ORDERED);
        assertThat(order.arrival()).isEmpty();
    }

    @Test
    void 入荷済の発注には入荷を登録できない() {
        PurchaseOrder order = order(20, d(5));
        order.receive(d(5), 20, null, d(5));

        assertThatThrownBy(() -> order.receive(d(5), 20, null, d(5)))
                .isInstanceOfSatisfying(DomainViolation.class, e -> assertThat(e.field()).isEqualTo("status"));
        assertThat(order.arrival()).isPresent();
    }

    @Test
    void 入荷日が今日より未来なら登録できない() {
        PurchaseOrder order = order(20, d(5));

        assertThatThrownBy(() -> order.receive(d(6), 20, null, d(5)))
                .isInstanceOfSatisfying(DomainViolation.class, e -> assertThat(e.field()).isEqualTo("arrivalDate"));
        assertThat(order.status()).isEqualTo(OrderStatus.ORDERED);
    }

    @Test
    void 入荷日が発注日より前なら登録できない() {
        PurchaseOrder order = order(20, d(5));

        assertThatThrownBy(() -> order.receive(d(1).minusDays(1), 20, null, d(5)))
                .isInstanceOfSatisfying(DomainViolation.class, e -> assertThat(e.field()).isEqualTo("arrivalDate"));
    }

    @Test
    void 入荷日は必須() {
        PurchaseOrder order = order(20, d(5));

        assertThatThrownBy(() -> order.receive(null, 20, null, d(5)))
                .isInstanceOfSatisfying(DomainViolation.class, e -> assertThat(e.field()).isEqualTo("arrivalDate"));
    }

    @Test
    void 備考は前後の空白を除き_空なら持たない() {
        PurchaseOrder order = order(20, d(5));

        assertThat(order.receive(d(5), 20, "  ", d(5)).note()).isNull();
    }

    @Test
    void 復元した発注はIDと状態を保つ() {
        PurchaseOrder restored = PurchaseOrder.restore(new PurchaseOrderId(5L), 1L, 7L, 20, TODAY, d(5),
                OrderStatus.RECEIVED, 2L, new Arrival(d(5), 18, -2, null));

        assertThat(restored.id()).isEqualTo(new PurchaseOrderId(5L));
        assertThat(restored.status()).isEqualTo(OrderStatus.RECEIVED);
        assertThat(restored.version()).isEqualTo(2L);
        assertThat(restored.arrival()).isPresent();
    }

    @Test
    void IDを採番して返す() {
        PurchaseOrder saved = order(20, d(5)).withId(new PurchaseOrderId(9L));

        assertThat(saved.id()).isEqualTo(new PurchaseOrderId(9L));
    }

    @Test
    void 状態の表示名() {
        assertThat(OrderStatus.ORDERED.label()).isEqualTo("発注済");
        assertThat(OrderStatus.RECEIVED.label()).isEqualTo("入荷済");
    }
}
