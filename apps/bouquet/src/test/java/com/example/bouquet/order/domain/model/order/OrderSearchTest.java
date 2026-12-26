package com.example.bouquet.order.domain.model.order;

import com.example.bouquet.order.domain.model.DomainViolation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 受注の絞り込み（US-08）。条件は AND。日付は端を含む期間で、片方だけも指定できる。 */
class OrderSearchTest {

    private static final OrderingWindow WINDOW = new OrderingWindow(LocalTime.of(12, 0));
    private static final LocalDateTime MORNING = LocalDateTime.of(2026, 6, 1, 10, 0);

    private static LocalDate d(int day) {
        return LocalDate.of(2026, 6, day);
    }

    /** 届け日 delivery（出荷日はその前日）の受注。 */
    private static Order order(int deliveryDay, OrderStatus status) {
        return Order.restore(new OrderId(1L), "k", 5L, 10L, "バラの花束", 5000, List.of(new OrderedLine(1L, 3)),
                new Destination("山田花子", "東京都千代田区 1-1", "03-0000-0000"), d(deliveryDay), null, status, 0,
                MORNING, 0L);
    }

    @Test
    void 条件がなければすべての受注に一致する() {
        assertThat(OrderSearch.none().matches(order(10, OrderStatus.ORDERED))).isTrue();
        assertThat(OrderSearch.none().matches(order(10, OrderStatus.SHIPPED))).isTrue();
        assertThat(OrderSearch.none().isEmpty()).isTrue();
    }

    @ParameterizedTest(name = "出荷日 06-{0} は 06-09〜06-11 に一致 = {1}")
    @CsvSource({"8, false", "9, true", "10, true", "11, true", "12, false"})
    void 出荷日の期間は端を含む(int shipDay, boolean expected) {
        OrderSearch search = OrderSearch.of(d(9), d(11), null, null, null);

        assertThat(search.matches(order(shipDay + 1, OrderStatus.ORDERED))).isEqualTo(expected);
        assertThat(search.isEmpty()).isFalse();
    }

    @ParameterizedTest(name = "届け日 06-{0} は 06-10〜06-12 に一致 = {1}")
    @CsvSource({"9, false", "10, true", "11, true", "12, true", "13, false"})
    void 届け日の期間は端を含む(int deliveryDay, boolean expected) {
        OrderSearch search = OrderSearch.of(null, null, d(10), d(12), null);

        assertThat(search.matches(order(deliveryDay, OrderStatus.ORDERED))).isEqualTo(expected);
    }

    @Test
    void 開始だけ_または終了だけでも指定できる() {
        assertThat(OrderSearch.of(d(9), null, null, null, null).matches(order(8, OrderStatus.ORDERED))).isFalse();
        assertThat(OrderSearch.of(d(9), null, null, null, null).matches(order(30, OrderStatus.ORDERED))).isTrue();
        assertThat(OrderSearch.of(null, d(9), null, null, null).matches(order(10, OrderStatus.ORDERED))).isTrue();
        assertThat(OrderSearch.of(null, d(9), null, null, null).matches(order(11, OrderStatus.ORDERED))).isFalse();
        assertThat(OrderSearch.of(null, null, d(10), null, null).matches(order(9, OrderStatus.ORDERED))).isFalse();
        assertThat(OrderSearch.of(null, null, null, d(10), null).matches(order(11, OrderStatus.ORDERED))).isFalse();
    }

    @Test
    void 同じ日を両方に入れれば単日になる() {
        OrderSearch search = OrderSearch.of(d(9), d(9), null, null, null);

        assertThat(search.matches(order(10, OrderStatus.ORDERED))).isTrue();
        assertThat(search.matches(order(11, OrderStatus.ORDERED))).isFalse();
    }

    @Test
    void 状態で絞り込める() {
        OrderSearch shipped = OrderSearch.of(null, null, null, null, OrderStatus.SHIPPED);

        assertThat(shipped.matches(order(10, OrderStatus.SHIPPED))).isTrue();
        assertThat(shipped.matches(order(10, OrderStatus.ORDERED))).isFalse();
    }

    @Test
    void 条件はすべて満たす受注だけに一致する() {
        OrderSearch search = OrderSearch.of(d(9), d(9), d(10), d(10), OrderStatus.ORDERED);

        assertThat(search.matches(order(10, OrderStatus.ORDERED))).isTrue();
        assertThat(search.matches(order(10, OrderStatus.SHIPPED))).isFalse();
        assertThat(search.matches(order(11, OrderStatus.ORDERED))).isFalse();
    }

    @Test
    void 出荷日の終了が開始より前なら指定できない() {
        assertThatThrownBy(() -> OrderSearch.of(d(10), d(9), null, null, null))
                .isInstanceOfSatisfying(DomainViolation.class, e -> assertThat(e.field()).isEqualTo("shipDateTo"));
    }

    @Test
    void 届け日の終了が開始より前なら指定できない() {
        assertThatThrownBy(() -> OrderSearch.of(null, null, d(10), d(9), null))
                .isInstanceOfSatisfying(DomainViolation.class,
                        e -> assertThat(e.field()).isEqualTo("deliveryDateTo"));
    }

    @Test
    void 開始と終了が同じ日なら指定できる() {
        assertThat(OrderSearch.of(d(9), d(9), d(10), d(10), null)).isNotNull();
    }
}
