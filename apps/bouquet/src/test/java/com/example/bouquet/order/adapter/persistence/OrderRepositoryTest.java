package com.example.bouquet.order.adapter.persistence;

import com.example.bouquet.order.domain.model.order.Destination;
import com.example.bouquet.order.domain.model.order.Order;
import com.example.bouquet.order.domain.model.order.OrderId;
import com.example.bouquet.order.domain.model.order.OrderRepository;
import com.example.bouquet.order.domain.model.order.OrderSearch;
import com.example.bouquet.order.domain.model.order.OrderStatus;
import com.example.bouquet.order.domain.model.order.OrderedLine;
import com.example.bouquet.order.domain.model.order.OrderingWindow;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.boot.test.autoconfigure.MybatisTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 結合テスト（H2。PostgreSQL 互換モード）。V1〜V4 のマイグレーションが適用された DB に対して実行する。 */
@MybatisTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(MyBatisOrderRepository.class)
class OrderRepositoryTest {

    private static final LocalDateTime AT = LocalDateTime.of(2026, 6, 1, 10, 0);

    @Autowired
    OrderRepository repository;

    private Order saved(String key, long customerId, LocalDate delivery, LocalDateTime at) {
        Order order = Order.place(10L, key, customerId, "バラの花束", 5000,
                List.of(new OrderedLine(1L, 3), new OrderedLine(2L, 2)),
                new Destination("山田花子", "東京都千代田区 1-1", "03-0000-0000"), delivery, "おめでとう", at,
                new OrderingWindow(LocalTime.of(12, 0))).withId(repository.nextId());
        repository.save(order);
        return order;
    }

    @Test
    void 受注の番号は先に採番され_増えていく() {
        OrderId first = repository.nextId();
        OrderId second = repository.nextId();
        assertThat(second.value()).isGreaterThan(first.value());
    }

    @Test
    void 保存した受注を_構成と届け先を含めて復元できる() {
        Order order = saved("key-1", 5L, LocalDate.of(2026, 6, 10), AT);

        Order found = repository.findById(order.id()).orElseThrow();

        assertThat(found.customerId()).isEqualTo(5L);
        assertThat(found.productId()).isEqualTo(10L);
        assertThat(found.productName()).isEqualTo("バラの花束");
        assertThat(found.price()).isEqualTo(5000);
        assertThat(found.deliveryDate()).isEqualTo(LocalDate.of(2026, 6, 10));
        assertThat(found.shipDate()).isEqualTo(LocalDate.of(2026, 6, 9));
        assertThat(found.message()).isEqualTo("おめでとう");
        assertThat(found.status()).isEqualTo(OrderStatus.ORDERED);
        assertThat(found.changeCount()).isZero();
        assertThat(found.orderedAt()).isEqualTo(AT);
        assertThat(found.destination()).isEqualTo(new Destination("山田花子", "東京都千代田区 1-1", "03-0000-0000"));
        assertThat(found.lines()).containsExactly(new OrderedLine(1L, 3), new OrderedLine(2L, 2));
    }

    @Test
    void 注文キーで検索できる() {
        Order order = saved("key-1", 5L, LocalDate.of(2026, 6, 10), AT);
        assertThat(repository.findByOrderKey("key-1")).get().extracting(Order::id).isEqualTo(order.id());
        assertThat(repository.findByOrderKey("other")).isEmpty();
    }

    @Test
    void 同じ注文キーは保存できない() {
        saved("key-1", 5L, LocalDate.of(2026, 6, 10), AT);
        assertThatThrownBy(() -> saved("key-1", 5L, LocalDate.of(2026, 6, 11), AT))
                .isInstanceOf(OrderRepository.DuplicateOrderKey.class);
    }

    @Test
    void 一覧は届け日の昇順() {
        saved("a", 5L, LocalDate.of(2026, 6, 12), AT);
        saved("b", 6L, LocalDate.of(2026, 6, 10), AT);
        assertThat(repository.findAll()).extracting(Order::deliveryDate)
                .containsExactly(LocalDate.of(2026, 6, 10), LocalDate.of(2026, 6, 12));
    }

    @Test
    void 得意先の受注は自分のものだけで_注文日時の新しい順() {
        saved("a", 5L, LocalDate.of(2026, 6, 12), AT);
        saved("b", 5L, LocalDate.of(2026, 6, 11), AT.plusHours(1));
        saved("c", 6L, LocalDate.of(2026, 6, 10), AT);
        assertThat(repository.findByCustomerId(5L)).extracting(Order::orderKey).containsExactly("b", "a");
        assertThat(repository.findByCustomerId(99L)).isEmpty();
    }

    @Test
    void 出荷済にでき_同じ受注を二度目に出荷済にしようとすると更新されない() {
        Order order = saved("key-ship", 5L, LocalDate.of(2026, 6, 10), AT);

        assertThat(repository.markShipped(order.id())).isTrue();
        assertThat(repository.markShipped(order.id())).isFalse();
        assertThat(repository.findById(order.id()).orElseThrow().status()).isEqualTo(OrderStatus.SHIPPED);
    }

    @Test
    void 出荷対象は_出荷日が指定の日以前の受注済を出荷日の順に返す() {
        Order late = saved("key-a", 5L, LocalDate.of(2026, 6, 12), AT);   // 出荷日 06-11
        Order today = saved("key-b", 5L, LocalDate.of(2026, 6, 10), AT);  // 出荷日 06-09
        Order future = saved("key-c", 5L, LocalDate.of(2026, 6, 20), AT); // 出荷日 06-19
        Order shipped = saved("key-d", 5L, LocalDate.of(2026, 6, 9), AT); // 出荷日 06-08
        repository.markShipped(shipped.id());

        List<Order> targets = repository.findOrderedByShipDateUpTo(LocalDate.of(2026, 6, 11));

        assertThat(targets).extracting(Order::id).containsExactly(today.id(), late.id());
        assertThat(targets).doesNotContain(future, shipped);
    }

    // ---- 絞り込み（US-08） ----

    private List<Order> seedForSearch() {
        Order a = saved("s-a", 5L, LocalDate.of(2026, 6, 10), AT);
        Order b = saved("s-b", 5L, LocalDate.of(2026, 6, 12), AT);
        Order c = saved("s-c", 6L, LocalDate.of(2026, 6, 12), AT);
        Order d = saved("s-d", 6L, LocalDate.of(2026, 6, 15), AT);
        repository.markShipped(b.id());
        repository.markShipped(d.id());
        return repository.findAll();
    }

    @Test
    void 出荷済の件数は_出荷日が指定の日の出荷済だけを数える() {
        seedForSearch();   // 出荷済は s-b（届け日 6/12 → 出荷日 6/11）と s-d（6/15 → 6/14）

        assertThat(repository.countShippedOn(LocalDate.of(2026, 6, 11))).isEqualTo(1);
        assertThat(repository.countShippedOn(LocalDate.of(2026, 6, 14))).isEqualTo(1);
        assertThat(repository.countShippedOn(LocalDate.of(2026, 6, 9))).isZero();   // s-a は未出荷
    }

    @Test
    void 条件がなければ_届け日の昇順ですべての受注を返す() {
        seedForSearch();

        assertThat(repository.search(OrderSearch.none())).extracting(o -> o.orderKey())
                .containsExactly("s-a", "s-b", "s-c", "s-d");
    }

    @Test
    void 絞り込みの結果は_ドメインの一致の定義と同じである() {
        List<Order> all = seedForSearch();
        LocalDate d10 = LocalDate.of(2026, 6, 10);
        LocalDate d11 = LocalDate.of(2026, 6, 11);
        LocalDate d12 = LocalDate.of(2026, 6, 12);
        LocalDate d13 = LocalDate.of(2026, 6, 13);
        LocalDate d16 = LocalDate.of(2026, 6, 16);
        List<OrderSearch> searches = List.of(
                OrderSearch.of(d11, d11, null, null, null),
                OrderSearch.of(d11, null, null, null, null),
                OrderSearch.of(null, d11, null, null, null),
                OrderSearch.of(null, null, d12, d12, null),
                OrderSearch.of(null, null, d12, null, null),
                OrderSearch.of(null, null, null, d12, null),
                OrderSearch.of(null, null, null, null, OrderStatus.SHIPPED),
                OrderSearch.of(null, null, null, null, OrderStatus.ORDERED),
                OrderSearch.of(d11, d11, d12, d12, OrderStatus.SHIPPED),
                OrderSearch.of(d10, d16, d10, d16, OrderStatus.ORDERED),
                OrderSearch.of(d13, d16, null, null, null));

        for (OrderSearch search : searches) {
            assertThat(repository.search(search)).as(search.toString())
                    .extracting(o -> o.id().value())
                    .containsExactlyElementsOf(all.stream().filter(search::matches).map(o -> o.id().value()).toList());
        }
    }

    @Test
    void 絞り込みの結果は_構成と届け先を含めて復元される() {
        seedForSearch();

        Order found = repository.search(OrderSearch.of(null, null, LocalDate.of(2026, 6, 10),
                LocalDate.of(2026, 6, 10), null)).getFirst();

        assertThat(found.lines()).containsExactlyInAnyOrder(new OrderedLine(1L, 3), new OrderedLine(2L, 2));
        assertThat(found.destination().name()).isEqualTo("山田花子");
    }

    // ---- 届け日の変更の条件つき更新（ADR-0010。受注の行ロックは使わない）----

    private static final LocalDate TODAY = LocalDate.of(2026, 6, 1);

    @Test
    void 届け日の変更を適用でき_届け日と出荷日と変更回数と版が更新される() {
        Order before = saved("key-chg", 5L, LocalDate.of(2026, 6, 10), AT);
        Order after = before.changeDeliveryDate(LocalDate.of(2026, 6, 12), TODAY);

        assertThat(repository.applyDeliveryDateChange(before, after)).isTrue();

        Order found = repository.findById(before.id()).orElseThrow();
        assertThat(found.deliveryDate()).isEqualTo(LocalDate.of(2026, 6, 12));
        assertThat(found.shipDate()).isEqualTo(LocalDate.of(2026, 6, 11));
        assertThat(found.changeCount()).isEqualTo(1);
        assertThat(found.version()).isEqualTo(before.version() + 1);
        assertThat(found.status()).isEqualTo(OrderStatus.ORDERED);
        assertThat(found.lines()).hasSize(2);
    }

    @Test
    void 読んだあとに別の変更が入っていたら_更新されず行は変わらない() {
        Order before = saved("key-stale", 5L, LocalDate.of(2026, 6, 10), AT);
        Order first = before.changeDeliveryDate(LocalDate.of(2026, 6, 12), TODAY);
        Order second = before.changeDeliveryDate(LocalDate.of(2026, 6, 14), TODAY);
        assertThat(repository.applyDeliveryDateChange(before, first)).isTrue();

        assertThat(repository.applyDeliveryDateChange(before, second)).isFalse();

        Order found = repository.findById(before.id()).orElseThrow();
        assertThat(found.deliveryDate()).isEqualTo(LocalDate.of(2026, 6, 12));
        assertThat(found.changeCount()).isEqualTo(1);
    }

    @Test
    void 読んだあとに出荷済になっていたら_更新されない() {
        Order before = saved("key-shipped", 5L, LocalDate.of(2026, 6, 10), AT);
        Order after = before.changeDeliveryDate(LocalDate.of(2026, 6, 12), TODAY);
        repository.markShipped(before.id());

        assertThat(repository.applyDeliveryDateChange(before, after)).isFalse();

        Order found = repository.findById(before.id()).orElseThrow();
        assertThat(found.deliveryDate()).isEqualTo(LocalDate.of(2026, 6, 10));
        assertThat(found.changeCount()).isZero();
        assertThat(found.status()).isEqualTo(OrderStatus.SHIPPED);
    }
}
