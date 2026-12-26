package com.example.bouquet.order.domain.model.order;

import com.example.bouquet.order.domain.model.DomainViolation;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OrderTest {

    private static final OrderingWindow WINDOW = new OrderingWindow(LocalTime.of(12, 0));
    private static final LocalDateTime MORNING = LocalDateTime.of(2026, 6, 1, 10, 0);
    private static final Destination DESTINATION = new Destination("山田花子", "東京都千代田区 1-1", "03-0000-0000");
    private static final List<OrderedLine> LINES = List.of(new OrderedLine(1L, 3));

    private Order place(LocalDate delivery, LocalDateTime at) {
        return Order.place(10L, "key-1", 5L, "バラの花束", 5000, LINES, DESTINATION, delivery, "おめでとう", at, WINDOW);
    }

    @Test
    void 受注済で登録され_受注時の商品と構成と届け先を複写して持つ() {
        Order order = place(LocalDate.of(2026, 6, 10), MORNING);

        assertThat(order.status()).isEqualTo(OrderStatus.ORDERED);
        assertThat(order.customerId()).isEqualTo(5L);
        assertThat(order.productId()).isEqualTo(10L);
        assertThat(order.productName()).isEqualTo("バラの花束");
        assertThat(order.price()).isEqualTo(5000);
        assertThat(order.lines()).containsExactly(new OrderedLine(1L, 3));
        assertThat(order.destination()).isEqualTo(DESTINATION);
        assertThat(order.message()).isEqualTo("おめでとう");
        assertThat(order.changeCount()).isZero();
        assertThat(order.orderedAt()).isEqualTo(MORNING);
    }

    @Test
    void 保存された受注を復元でき_注文キー_届け日_変更回数_版_状態の表示名を読める() {
        Order restored = Order.restore(new OrderId(7L), "key-9", 5L, 10L, "バラの花束", 5000, LINES, DESTINATION,
                LocalDate.of(2026, 6, 10), "おめでとう", OrderStatus.ORDERED, 2, MORNING, 4L);

        assertThat(restored).isNotNull();
        assertThat(restored.id()).isEqualTo(new OrderId(7L));
        assertThat(restored.orderKey()).isEqualTo("key-9");
        assertThat(restored.deliveryDate()).isEqualTo(LocalDate.of(2026, 6, 10));
        assertThat(restored.changeCount()).isEqualTo(2);
        assertThat(restored.version()).isEqualTo(4L);
        assertThat(restored.status().label()).isNotBlank();
    }

    @Test
    void 文字列表現は受注の状態と届け日を含み_届け先は氏名を含む() {
        Order order = place(LocalDate.of(2026, 6, 10), MORNING);

        assertThat(order.toString()).contains("2026-06-10").contains(order.status().toString());
    }

    @Test
    void 届け先の前後の空白は取り除かれ_文字列表現に個人情報を出さない() {
        Destination destination = new Destination("  山田花子 ", " 東京都千代田区 1-1 ", " 03-0000-0000 ");

        assertThat(destination.name()).isEqualTo("山田花子");
        assertThat(destination.address()).isEqualTo("東京都千代田区 1-1");
        assertThat(destination.phone()).isEqualTo("03-0000-0000");
        assertThat(destination.toString()).isEqualTo("Destination[****]")
                .doesNotContain("山田").doesNotContain("03-");
    }

    @Test
    void 出荷日は届け日の前日である() {
        assertThat(place(LocalDate.of(2026, 6, 10), MORNING).shipDate()).isEqualTo(LocalDate.of(2026, 6, 9));
        assertThat(place(LocalDate.of(2026, 7, 1), MORNING).shipDate()).isEqualTo(LocalDate.of(2026, 6, 30));
    }

    @Test
    void 締め時刻の前なら出荷日が当日の注文を受け付ける() {
        Order order = place(LocalDate.of(2026, 6, 2), LocalDateTime.of(2026, 6, 1, 11, 59));
        assertThat(order.shipDate()).isEqualTo(LocalDate.of(2026, 6, 1));
    }

    @Test
    void 締め時刻ちょうどから出荷日が当日の注文を受け付けない() {
        assertThatThrownBy(() -> place(LocalDate.of(2026, 6, 2), LocalDateTime.of(2026, 6, 1, 12, 0)))
                .isInstanceOf(DomainViolation.class).extracting("field").isEqualTo("deliveryDate");
    }

    @Test
    void 締め時刻の後は翌日出荷の注文を受け付ける() {
        Order order = place(LocalDate.of(2026, 6, 3), LocalDateTime.of(2026, 6, 1, 18, 0));
        assertThat(order.shipDate()).isEqualTo(LocalDate.of(2026, 6, 2));
    }

    @Test
    void 過去や当日の届け日は受け付けない() {
        assertThatThrownBy(() -> place(LocalDate.of(2026, 6, 1), MORNING)).isInstanceOf(DomainViolation.class);
        assertThatThrownBy(() -> place(LocalDate.of(2026, 5, 20), MORNING)).isInstanceOf(DomainViolation.class);
    }

    @Test
    void 拒否の理由に最短の届け日が含まれる() {
        assertThatThrownBy(() -> place(LocalDate.of(2026, 6, 1), MORNING))
                .hasMessageContaining("2026-06-02");
        assertThatThrownBy(() -> place(LocalDate.of(2026, 6, 2), LocalDateTime.of(2026, 6, 1, 13, 0)))
                .hasMessageContaining("2026-06-03");
    }

    @Test
    void 届け日が未入力なら受け付けない() {
        assertThatThrownBy(() -> place(null, MORNING)).isInstanceOf(DomainViolation.class)
                .extracting("field").isEqualTo("deliveryDate");
    }

    @Test
    void 届け先の氏名_住所_電話番号は必須() {
        assertThatThrownBy(() -> new Destination("", "住所", "03")).extracting("field").isEqualTo("destinationName");
        assertThatThrownBy(() -> new Destination("氏名", " ", "03")).extracting("field").isEqualTo("destinationAddress");
        assertThatThrownBy(() -> new Destination("氏名", "住所", null)).extracting("field").isEqualTo("destinationPhone");
    }

    @Test
    void 届け先の長さの上限は氏名100_住所300_電話30() {
        assertThat(new Destination("あ".repeat(100), "あ".repeat(300), "1".repeat(30))).isNotNull();
        assertThatThrownBy(() -> new Destination("あ".repeat(101), "住所", "03")).isInstanceOf(DomainViolation.class);
        assertThatThrownBy(() -> new Destination("氏名", "あ".repeat(301), "03")).isInstanceOf(DomainViolation.class);
        assertThatThrownBy(() -> new Destination("氏名", "住所", "1".repeat(31))).isInstanceOf(DomainViolation.class);
    }

    @Test
    void お届けメッセージは任意で500文字まで() {
        LocalDate delivery = LocalDate.of(2026, 6, 10);
        assertThat(Order.place(10L, "k", 5L, "商品", 100, LINES, DESTINATION, delivery, null, MORNING, WINDOW)
                .message()).isNull();
        assertThat(Order.place(10L, "k", 5L, "商品", 100, LINES, DESTINATION, delivery, "  ", MORNING, WINDOW)
                .message()).isNull();
        assertThat(Order.place(10L, "k", 5L, "商品", 100, LINES, DESTINATION, delivery, "あ".repeat(500), MORNING,
                WINDOW).message()).hasSize(500);
        assertThatThrownBy(() -> Order.place(10L, "k", 5L, "商品", 100, LINES, DESTINATION, delivery,
                "あ".repeat(501), MORNING, WINDOW)).isInstanceOf(DomainViolation.class)
                .extracting("field").isEqualTo("message");
    }

    @Test
    void 商品の構成が空なら受け付けない() {
        assertThatThrownBy(() -> Order.place(10L, "k", 5L, "商品", 100, List.of(), DESTINATION,
                LocalDate.of(2026, 6, 10), null, MORNING, WINDOW)).isInstanceOf(DomainViolation.class);
    }

    @Test
    void 注文キーは必須で40文字まで() {
        LocalDate delivery = LocalDate.of(2026, 6, 10);
        assertThatThrownBy(() -> Order.place(10L, " ", 5L, "商品", 100, LINES, DESTINATION, delivery, null, MORNING,
                WINDOW)).isInstanceOf(DomainViolation.class).extracting("field").isEqualTo("orderKey");
        assertThatThrownBy(() -> Order.place(10L, "k".repeat(41), 5L, "商品", 100, LINES, DESTINATION, delivery, null,
                MORNING, WINDOW)).isInstanceOf(DomainViolation.class);
        assertThat(Order.place(10L, "k".repeat(40), 5L, "商品", 100, LINES, DESTINATION, delivery, null, MORNING,
                WINDOW)).isNotNull();
    }

    @Test
    void 受注時の構成の行は数量が1以上() {
        assertThatThrownBy(() -> new OrderedLine(1L, 0)).isInstanceOf(DomainViolation.class);
        assertThat(new OrderedLine(1L, 1).quantity()).isEqualTo(1);
    }

    @Test
    void 採番された受注IDを付けられる() {
        Order order = place(LocalDate.of(2026, 6, 10), MORNING);
        assertThat(order.id()).isNull();
        assertThat(order.withId(new OrderId(7L)).id()).isEqualTo(new OrderId(7L));
    }

    @Test
    void 受注の氏名や住所をtoStringに出さない() {
        assertThat(place(LocalDate.of(2026, 6, 10), MORNING).toString()).doesNotContain("山田花子")
                .doesNotContain("千代田区");
        assertThat(DESTINATION.toString()).doesNotContain("山田花子").doesNotContain("03-0000-0000");
    }

    // 届け日 06-10 の受注の出荷日は 06-09

    @Test
    void 出荷日の当日に出荷すると出荷済になり_ほかの項目は変わらない() {
        Order order = place(LocalDate.of(2026, 6, 10), MORNING);

        Order shipped = order.ship(LocalDate.of(2026, 6, 9));

        assertThat(shipped.status()).isEqualTo(OrderStatus.SHIPPED);
        assertThat(shipped.deliveryDate()).isEqualTo(order.deliveryDate());
        assertThat(shipped.lines()).isEqualTo(order.lines());
        assertThat(order.status()).isEqualTo(OrderStatus.ORDERED);
    }

    @Test
    void 出荷日が過ぎていても受注済なら救済として出荷できる() {
        Order order = place(LocalDate.of(2026, 6, 10), MORNING);

        assertThat(order.ship(LocalDate.of(2026, 6, 12)).status()).isEqualTo(OrderStatus.SHIPPED);
    }

    @Test
    void 出荷日が今日より後なら出荷できない() {
        Order order = place(LocalDate.of(2026, 6, 10), MORNING);

        assertThatThrownBy(() -> order.ship(LocalDate.of(2026, 6, 8))).isInstanceOf(DomainViolation.class)
                .hasMessageContaining("出荷日");
    }

    @Test
    void すでに出荷済の受注は出荷できない() {
        Order shipped = place(LocalDate.of(2026, 6, 10), MORNING).ship(LocalDate.of(2026, 6, 9));

        assertThatThrownBy(() -> shipped.ship(LocalDate.of(2026, 6, 9))).isInstanceOf(DomainViolation.class)
                .hasMessageContaining("出荷済");
    }

    // ---- 届け日の変更（US-17・18。変更を確定したときだけ回数が増える）----

    private static final LocalDate TODAY = LocalDate.of(2026, 6, 1);

    private Order restored(LocalDate delivery, OrderStatus status, int changeCount) {
        return Order.restore(new OrderId(7L), "key-9", 5L, 10L, "バラの花束", 5000, LINES, DESTINATION,
                delivery, null, status, changeCount, MORNING, 0L);
    }

    @Test
    void 届け日を変更すると_届け日と出荷日が新しくなり_変更回数が1増える() {
        Order changed = restored(LocalDate.of(2026, 6, 10), OrderStatus.ORDERED, 0)
                .changeDeliveryDate(LocalDate.of(2026, 6, 12), TODAY);

        assertThat(changed.deliveryDate()).isEqualTo(LocalDate.of(2026, 6, 12));
        assertThat(changed.shipDate()).isEqualTo(LocalDate.of(2026, 6, 11));
        assertThat(changed.changeCount()).isEqualTo(1);
        assertThat(changed.status()).isEqualTo(OrderStatus.ORDERED);
        assertThat(changed.id()).isEqualTo(new OrderId(7L));
        assertThat(changed.lines()).containsExactly(new OrderedLine(1L, 3));
    }

    @Test
    void 変更回数が2回なら_3回目の変更ができる() {
        Order changed = restored(LocalDate.of(2026, 6, 10), OrderStatus.ORDERED, 2)
                .changeDeliveryDate(LocalDate.of(2026, 6, 12), TODAY);

        assertThat(changed.changeCount()).isEqualTo(3);
    }

    @Test
    void 変更回数が3回なら_これ以上変更できない() {
        Order order = restored(LocalDate.of(2026, 6, 10), OrderStatus.ORDERED, 3);

        assertThatThrownBy(() -> order.changeDeliveryDate(LocalDate.of(2026, 6, 12), TODAY))
                .isInstanceOf(DomainViolation.class)
                .satisfies(e -> assertThat(((DomainViolation) e).field()).isEqualTo("changeCount"))
                .hasMessageContaining("3 回");
    }

    @Test
    void 出荷済の受注は変更できない() {
        Order order = restored(LocalDate.of(2026, 6, 10), OrderStatus.SHIPPED, 0);

        assertThatThrownBy(() -> order.changeDeliveryDate(LocalDate.of(2026, 6, 12), TODAY))
                .isInstanceOf(DomainViolation.class)
                .satisfies(e -> assertThat(((DomainViolation) e).field()).isEqualTo("status"));
    }

    @Test
    void 元の出荷日が今日なら_期限を過ぎているので変更できない() {
        // 届け日 6/2 の出荷日は 6/1（今日）。計画 B4: 元の出荷日が今日より後のあいだだけ
        Order order = restored(LocalDate.of(2026, 6, 2), OrderStatus.ORDERED, 0);

        assertThatThrownBy(() -> order.changeDeliveryDate(LocalDate.of(2026, 6, 12), TODAY))
                .isInstanceOf(DomainViolation.class)
                .satisfies(e -> assertThat(((DomainViolation) e).field()).isEqualTo("shipDate"));
    }

    @Test
    void 元の出荷日が明日なら_変更できる() {
        Order changed = restored(LocalDate.of(2026, 6, 3), OrderStatus.ORDERED, 0)
                .changeDeliveryDate(LocalDate.of(2026, 6, 12), TODAY);

        assertThat(changed.deliveryDate()).isEqualTo(LocalDate.of(2026, 6, 12));
    }

    @Test
    void 新しい出荷日が今日なら_変更できる() {
        // 新しい届け日 6/2 の出荷日は 6/1（今日）
        Order changed = restored(LocalDate.of(2026, 6, 10), OrderStatus.ORDERED, 0)
                .changeDeliveryDate(LocalDate.of(2026, 6, 2), TODAY);

        assertThat(changed.shipDate()).isEqualTo(TODAY);
    }

    @Test
    void 新しい出荷日が今日より前なら_指定できる最短の届け日を示して変更できない() {
        Order order = restored(LocalDate.of(2026, 6, 10), OrderStatus.ORDERED, 0);

        assertThatThrownBy(() -> order.changeDeliveryDate(LocalDate.of(2026, 6, 1), TODAY))
                .isInstanceOf(DomainViolation.class)
                .satisfies(e -> assertThat(((DomainViolation) e).field()).isEqualTo("deliveryDate"))
                .hasMessageContaining("2026-06-02");
    }

    @Test
    void 届け日が空なら変更できない() {
        Order order = restored(LocalDate.of(2026, 6, 10), OrderStatus.ORDERED, 0);

        assertThatThrownBy(() -> order.changeDeliveryDate(null, TODAY))
                .isInstanceOf(DomainViolation.class)
                .satisfies(e -> assertThat(((DomainViolation) e).field()).isEqualTo("deliveryDate"));
    }

    @Test
    void 元と同じ届け日には変更できない() {
        Order order = restored(LocalDate.of(2026, 6, 10), OrderStatus.ORDERED, 0);

        assertThatThrownBy(() -> order.changeDeliveryDate(LocalDate.of(2026, 6, 10), TODAY))
                .isInstanceOf(DomainViolation.class)
                .satisfies(e -> assertThat(((DomainViolation) e).field()).isEqualTo("deliveryDate"))
                .hasMessageContaining("同じ");
    }
}
