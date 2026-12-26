package com.example.bouquet.datechange.adapter.persistence;

import com.example.bouquet.datechange.domain.model.request.DateChangeRequest;
import com.example.bouquet.datechange.domain.model.request.DateChangeRequestRepository;
import com.example.bouquet.datechange.domain.model.request.DateChangeRequestRepository.OpenRequestExists;
import com.example.bouquet.datechange.domain.model.request.RequestStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.boot.test.autoconfigure.MybatisTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * V7 のマイグレーションと申込のリポジトリを、実 PostgreSQL で確かめる（Testcontainers。Docker が必要）。
 * 申込中の重複を拒む UNIQUE と、状態と open_order_id の CHECK が、実 DB でも効くことを確かめる。
 */
@Tag("postgres")
@MybatisTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(MyBatisDateChangeRequestRepository.class)
@Testcontainers(disabledWithoutDocker = true)
// PostgreSQL は 1 回の制約違反でトランザクション全体が中断する。違反を連続して確かめるため、テストはトランザクションの外で流す
// （データは @AfterEach で消す）。
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class DateChangeRequestPostgresTest {

    private static final LocalDateTime AT = LocalDateTime.of(2026, 6, 1, 9, 30);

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
    DateChangeRequestRepository repository;
    @Autowired
    JdbcTemplate jdbc;

    @AfterEach
    void 作ったデータを消す() {
        jdbc.update("DELETE FROM dch_date_change_request");
    }

    private DateChangeRequest request(long orderId, int day) {
        return DateChangeRequest.request(orderId, LocalDate.of(2026, 6, day), AT);
    }

    @Test
    void 申込の保存と判断と最新の読み出しが_実のPostgreSQLでも動く() {
        DateChangeRequest first = repository.save(request(7L, 12));
        assertThat(repository.findOpenByOrderId(7L)).isPresent();
        assertThat(repository.findByIdForUpdate(first.id())).isPresent();

        assertThat(repository.decide(first.confirm(AT.plusHours(1)))).isTrue();
        assertThat(repository.decide(first.reject(AT.plusHours(2)))).isFalse();

        assertThat(repository.findById(first.id()).orElseThrow().status()).isEqualTo(RequestStatus.CONFIRMED);
        DateChangeRequest second = repository.save(request(7L, 14));
        assertThat(repository.findLatestByOrderId(7L).orElseThrow().id()).isEqualTo(second.id());
        assertThat(repository.findOpen()).extracting(DateChangeRequest::id).containsExactly(second.id());
    }

    @Test
    void 同じ受注の申込中の重複は_実のPostgreSQLのUNIQUEで拒まれる() {
        repository.save(request(7L, 12));

        assertThatThrownBy(() -> repository.save(request(7L, 14))).isInstanceOf(OpenRequestExists.class);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM dch_date_change_request", Integer.class)).isEqualTo(1);
    }

    @Test
    void 状態と申込中の受注IDが食い違う行は_CHECKで拒まれる() {
        assertThatThrownBy(() -> jdbc.update("INSERT INTO dch_date_change_request (order_id, "
                + "requested_delivery_date, status, requested_at, open_order_id) "
                + "VALUES (7, DATE '2026-06-12', 'CONFIRMED', TIMESTAMP '2026-06-01 09:30:00', 7)"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("INSERT INTO dch_date_change_request (order_id, "
                + "requested_delivery_date, status, requested_at, open_order_id) "
                + "VALUES (7, DATE '2026-06-12', 'REQUESTED', TIMESTAMP '2026-06-01 09:30:00', NULL)"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("INSERT INTO dch_date_change_request (order_id, "
                + "requested_delivery_date, status, requested_at, open_order_id) "
                + "VALUES (7, DATE '2026-06-12', 'UNKNOWN', TIMESTAMP '2026-06-01 09:30:00', NULL)"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
