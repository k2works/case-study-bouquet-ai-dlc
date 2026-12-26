package com.example.bouquet.order.adapter.persistence;

import com.example.bouquet.order.domain.model.order.Destination;
import com.example.bouquet.order.domain.model.order.Order;
import com.example.bouquet.order.domain.model.order.OrderRepository;
import com.example.bouquet.order.domain.model.order.OrderSearch;
import com.example.bouquet.order.domain.model.order.OrderStatus;
import com.example.bouquet.order.domain.model.order.OrderedLine;
import com.example.bouquet.order.domain.model.order.OrderingWindow;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.boot.test.autoconfigure.MybatisTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 受注の絞り込みの動的 SQL を、実 PostgreSQL で確かめる（Testcontainers。Docker が必要）。
 * H2（PostgreSQL 互換モード）では通っても、実 DB の型や比較で結果が変わらないことを、
 * ドメインの一致の定義（{@link OrderSearch#matches}）との一致で検証する。
 */
@Tag("postgres")
@MybatisTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(MyBatisOrderRepository.class)
@Testcontainers(disabledWithoutDocker = true)
class OrderSearchPostgresTest {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
    }

    @Autowired
    OrderRepository repository;

    private Order saved(String key, LocalDate delivery) {
        Order order = Order.place(10L, key, 5L, "バラの花束", 5000, List.of(new OrderedLine(1L, 3)),
                new Destination("山田花子", "東京都千代田区 1-1", "03-0000-0000"), delivery, "おめでとう",
                LocalDateTime.of(2026, 6, 1, 10, 0), new OrderingWindow(LocalTime.of(12, 0)))
                .withId(repository.nextId());
        repository.save(order);
        return order;
    }

    @Test
    void 絞り込みの結果は_実のPostgreSQLでも_ドメインの一致の定義と同じである() {
        saved("p-a", LocalDate.of(2026, 6, 10));
        Order b = saved("p-b", LocalDate.of(2026, 6, 12));
        saved("p-c", LocalDate.of(2026, 6, 12));
        Order d = saved("p-d", LocalDate.of(2026, 6, 15));
        repository.markShipped(b.id());
        repository.markShipped(d.id());
        List<Order> all = repository.findAll();
        LocalDate d10 = LocalDate.of(2026, 6, 10);
        LocalDate d11 = LocalDate.of(2026, 6, 11);
        LocalDate d12 = LocalDate.of(2026, 6, 12);
        LocalDate d16 = LocalDate.of(2026, 6, 16);
        List<OrderSearch> searches = List.of(
                OrderSearch.none(),
                OrderSearch.of(d11, d11, null, null, null),
                OrderSearch.of(d11, null, null, null, null),
                OrderSearch.of(null, d11, null, null, null),
                OrderSearch.of(null, null, d12, d12, null),
                OrderSearch.of(null, null, null, null, OrderStatus.SHIPPED),
                OrderSearch.of(null, null, null, null, OrderStatus.ORDERED),
                OrderSearch.of(d11, d11, d12, d12, OrderStatus.SHIPPED),
                OrderSearch.of(d10, d16, d10, d16, OrderStatus.ORDERED));

        assertThat(all).hasSizeGreaterThanOrEqualTo(4);
        for (OrderSearch search : searches) {
            List<Long> expected = all.stream().filter(search::matches).map(o -> o.id().value()).toList();
            assertThat(repository.search(search)).as(search.toString()).extracting(o -> o.id().value())
                    .containsExactlyElementsOf(expected);
        }
        // 条件が実際に結果を絞っていること（0 件や全件の一致で、成功にならないように）
        assertThat(repository.search(OrderSearch.of(d11, d11, null, null, null))).hasSize(2);
        assertThat(repository.search(OrderSearch.of(null, null, null, null, OrderStatus.SHIPPED))).hasSize(2);
    }
}
