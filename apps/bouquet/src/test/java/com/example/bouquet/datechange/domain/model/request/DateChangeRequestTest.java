package com.example.bouquet.datechange.domain.model.request;

import com.example.bouquet.datechange.domain.model.DomainViolation;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DateChangeRequestTest {

    private static final LocalDateTime REQUESTED_AT = LocalDateTime.of(2026, 6, 1, 9, 30);
    private static final LocalDateTime DECIDED_AT = LocalDateTime.of(2026, 6, 1, 15, 0);
    private static final LocalDate NEW_DELIVERY = LocalDate.of(2026, 6, 12);

    private DateChangeRequest requested() {
        return DateChangeRequest.request(7L, NEW_DELIVERY, REQUESTED_AT);
    }

    @Test
    void 申し込むと_申込中で_判断した日時はまだない() {
        DateChangeRequest request = requested();

        assertThat(request.status()).isEqualTo(RequestStatus.REQUESTED);
        assertThat(request.orderId()).isEqualTo(7L);
        assertThat(request.requestedDeliveryDate()).isEqualTo(NEW_DELIVERY);
        assertThat(request.requestedAt()).isEqualTo(REQUESTED_AT);
        assertThat(request.decidedAt()).isNull();
        assertThat(request.isDecided()).isFalse();
        assertThat(request.id()).isNull();
    }

    @Test
    void 申込中は_確定できる() {
        DateChangeRequest confirmed = requested().confirm(DECIDED_AT);

        assertThat(confirmed.status()).isEqualTo(RequestStatus.CONFIRMED);
        assertThat(confirmed.decidedAt()).isEqualTo(DECIDED_AT);
        assertThat(confirmed.isDecided()).isTrue();
        assertThat(confirmed.orderId()).isEqualTo(7L);
        assertThat(confirmed.requestedDeliveryDate()).isEqualTo(NEW_DELIVERY);
        assertThat(confirmed.requestedAt()).isEqualTo(REQUESTED_AT);
    }

    @Test
    void 申込中は_不可にできる() {
        DateChangeRequest rejected = requested().reject(DECIDED_AT);

        assertThat(rejected.status()).isEqualTo(RequestStatus.REJECTED);
        assertThat(rejected.decidedAt()).isEqualTo(DECIDED_AT);
        assertThat(rejected.isDecided()).isTrue();
    }

    @Test
    void 確定した申込は_もう一度確定も不可にもできない() {
        DateChangeRequest confirmed = requested().confirm(DECIDED_AT);

        assertThatThrownBy(() -> confirmed.confirm(DECIDED_AT)).isInstanceOf(DomainViolation.class)
                .satisfies(e -> assertThat(((DomainViolation) e).field()).isEqualTo("status"))
                .hasMessageContaining("判断済み");
        assertThatThrownBy(() -> confirmed.reject(DECIDED_AT)).isInstanceOf(DomainViolation.class)
                .satisfies(e -> assertThat(((DomainViolation) e).field()).isEqualTo("status"));
    }

    @Test
    void 不可にした申込は_もう一度確定も不可にもできない() {
        DateChangeRequest rejected = requested().reject(DECIDED_AT);

        assertThatThrownBy(() -> rejected.confirm(DECIDED_AT)).isInstanceOf(DomainViolation.class)
                .satisfies(e -> assertThat(((DomainViolation) e).field()).isEqualTo("status"));
        assertThatThrownBy(() -> rejected.reject(DECIDED_AT)).isInstanceOf(DomainViolation.class)
                .satisfies(e -> assertThat(((DomainViolation) e).field()).isEqualTo("status"));
    }

    @Test
    void 判断した日時が空なら_判断できない() {
        assertThatThrownBy(() -> requested().confirm(null)).isInstanceOf(DomainViolation.class)
                .satisfies(e -> assertThat(((DomainViolation) e).field()).isEqualTo("decidedAt"));
        assertThatThrownBy(() -> requested().reject(null)).isInstanceOf(DomainViolation.class)
                .satisfies(e -> assertThat(((DomainViolation) e).field()).isEqualTo("decidedAt"));
    }

    @Test
    void 受注の指定_新しい届け日_申込日時が欠けていると_申し込めない() {
        assertThatThrownBy(() -> DateChangeRequest.request(0L, NEW_DELIVERY, REQUESTED_AT))
                .isInstanceOf(DomainViolation.class)
                .satisfies(e -> assertThat(((DomainViolation) e).field()).isEqualTo("orderId"));
        assertThatThrownBy(() -> DateChangeRequest.request(7L, null, REQUESTED_AT))
                .isInstanceOf(DomainViolation.class)
                .satisfies(e -> assertThat(((DomainViolation) e).field()).isEqualTo("deliveryDate"));
        assertThatThrownBy(() -> DateChangeRequest.request(7L, NEW_DELIVERY, null))
                .isInstanceOf(DomainViolation.class)
                .satisfies(e -> assertThat(((DomainViolation) e).field()).isEqualTo("requestedAt"));
    }

    @Test
    void 保存された申込を復元でき_採番されたIDを持たせられる() {
        DateChangeRequest restored = DateChangeRequest.restore(new DateChangeRequestId(3L), 7L, NEW_DELIVERY,
                RequestStatus.CONFIRMED, REQUESTED_AT, DECIDED_AT);

        assertThat(restored.id()).isEqualTo(new DateChangeRequestId(3L));
        assertThat(restored.status()).isEqualTo(RequestStatus.CONFIRMED);
        assertThat(requested().withId(new DateChangeRequestId(9L)).id()).isEqualTo(new DateChangeRequestId(9L));
        assertThat(restored.toString()).contains("CONFIRMED").contains("7");
    }

    @Test
    void 状態には画面に出す名前がある() {
        assertThat(RequestStatus.REQUESTED.label()).isEqualTo("申込中");
        assertThat(RequestStatus.CONFIRMED.label()).isEqualTo("確定");
        assertThat(RequestStatus.REJECTED.label()).isEqualTo("不可");
    }
}
