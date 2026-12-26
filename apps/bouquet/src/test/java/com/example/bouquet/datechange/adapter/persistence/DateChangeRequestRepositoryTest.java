package com.example.bouquet.datechange.adapter.persistence;

import com.example.bouquet.datechange.domain.model.request.DateChangeRequest;
import com.example.bouquet.datechange.domain.model.request.DateChangeRequestId;
import com.example.bouquet.datechange.domain.model.request.DateChangeRequestRepository;
import com.example.bouquet.datechange.domain.model.request.DateChangeRequestRepository.OpenRequestExists;
import com.example.bouquet.datechange.domain.model.request.RequestStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.boot.test.autoconfigure.MybatisTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 結合テスト（H2。PostgreSQL 互換モード）。V7 のマイグレーションが適用された DB に対して実行する。 */
@MybatisTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(MyBatisDateChangeRequestRepository.class)
class DateChangeRequestRepositoryTest {

    private static final LocalDateTime AT = LocalDateTime.of(2026, 6, 1, 9, 30);
    private static final LocalDateTime DECIDED = LocalDateTime.of(2026, 6, 1, 15, 0);

    @Autowired
    DateChangeRequestRepository repository;
    @Autowired
    JdbcTemplate jdbc;

    @AfterEach
    void 作ったデータを消す() {
        jdbc.update("DELETE FROM dch_date_change_request");
    }

    private DateChangeRequest saved(long orderId, int day, LocalDateTime at) {
        return repository.save(DateChangeRequest.request(orderId, LocalDate.of(2026, 6, day), at));
    }

    @Test
    void 保存すると採番され_申込中として読み戻せる() {
        DateChangeRequest saved = saved(7L, 12, AT);

        assertThat(saved.id()).isNotNull();
        DateChangeRequest found = repository.findById(saved.id()).orElseThrow();
        assertThat(found.orderId()).isEqualTo(7L);
        assertThat(found.requestedDeliveryDate()).isEqualTo(LocalDate.of(2026, 6, 12));
        assertThat(found.status()).isEqualTo(RequestStatus.REQUESTED);
        assertThat(found.requestedAt()).isEqualTo(AT);
        assertThat(found.decidedAt()).isNull();
    }

    @Test
    void 存在しない申込は空() {
        assertThat(repository.findById(new DateChangeRequestId(999_999L))).isEmpty();
        assertThat(repository.findByIdForUpdate(new DateChangeRequestId(999_999L))).isEmpty();
        assertThat(repository.findOpenByOrderId(999_999L)).isEmpty();
    }

    @Test
    void 同じ受注に申込中があれば_重ねて保存できない() {
        saved(7L, 12, AT);

        assertThatThrownBy(() -> saved(7L, 14, AT.plusMinutes(1))).isInstanceOf(OpenRequestExists.class);
        assertThat(repository.findOpen()).hasSize(1);
    }

    @Test
    void 別の受注なら_申込中が並べる() {
        saved(7L, 12, AT);
        saved(8L, 12, AT);

        assertThat(repository.findOpen()).hasSize(2);
    }

    @Test
    void 判断済みになったあとは_同じ受注に新しく申し込める() {
        DateChangeRequest first = saved(7L, 12, AT);
        assertThat(repository.decide(first.reject(DECIDED))).isTrue();

        DateChangeRequest second = saved(7L, 14, AT.plusHours(1));

        assertThat(repository.findOpenByOrderId(7L)).get().extracting(DateChangeRequest::id).isEqualTo(second.id());
    }

    @Test
    void 判断を保存すると_状態と判断日時が変わり_申込中ではなくなる() {
        DateChangeRequest saved = saved(7L, 12, AT);

        assertThat(repository.decide(saved.confirm(DECIDED))).isTrue();

        DateChangeRequest found = repository.findById(saved.id()).orElseThrow();
        assertThat(found.status()).isEqualTo(RequestStatus.CONFIRMED);
        assertThat(found.decidedAt()).isEqualTo(DECIDED);
        assertThat(repository.findOpenByOrderId(7L)).isEmpty();
        assertThat(repository.findOpen()).isEmpty();
    }

    @Test
    void 判断済みの申込は_もう一度判断を保存しても更新されない() {
        DateChangeRequest saved = saved(7L, 12, AT);
        assertThat(repository.decide(saved.confirm(DECIDED))).isTrue();

        assertThat(repository.decide(saved.reject(DECIDED.plusHours(1)))).isFalse();

        assertThat(repository.findById(saved.id()).orElseThrow().status()).isEqualTo(RequestStatus.CONFIRMED);
    }

    @Test
    void 申込中の一覧は_申込日時の古い順() {
        saved(8L, 12, AT.plusHours(2));
        saved(7L, 12, AT);
        saved(9L, 12, AT.plusHours(1));

        assertThat(repository.findOpen()).extracting(DateChangeRequest::orderId).containsExactly(7L, 9L, 8L);
    }

    @Test
    void 受注の最新の申込は_申込日時の新しいもの() {
        DateChangeRequest first = saved(7L, 12, AT);
        repository.decide(first.reject(DECIDED));
        DateChangeRequest second = saved(7L, 14, AT.plusHours(1));
        repository.decide(second.confirm(DECIDED.plusHours(1)));

        assertThat(repository.findLatestByOrderId(7L)).get().extracting(DateChangeRequest::id)
                .isEqualTo(second.id());
        assertThat(repository.findLatestByOrderId(999_999L)).isEmpty();
    }

    @Test
    void 行ロックで読める() {
        DateChangeRequest saved = saved(7L, 12, AT);

        assertThat(repository.findByIdForUpdate(saved.id())).get().extracting(DateChangeRequest::orderId)
                .isEqualTo(7L);
    }
}
