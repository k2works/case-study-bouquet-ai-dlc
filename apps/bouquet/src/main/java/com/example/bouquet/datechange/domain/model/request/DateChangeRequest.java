package com.example.bouquet.datechange.domain.model.request;

import com.example.bouquet.datechange.domain.model.DomainViolation;
import org.jmolecules.ddd.annotation.AggregateRoot;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 届け日変更の申込（集約ルート）
 *
 * <p>得意先が申し込み、受注スタッフが確定か不可を判断する。判断した申込は変わらない（終端）。
 * 在庫が足りるか、受注が変更できるかは、この集約では判断しない（在庫の契約と受注が判断する。ADR-0010）。
 */
@AggregateRoot
public class DateChangeRequest {

    private final DateChangeRequestId id;
    private final long orderId;
    private final LocalDate requestedDeliveryDate;
    private final RequestStatus status;
    private final LocalDateTime requestedAt;
    private final LocalDateTime decidedAt;

    private DateChangeRequest(DateChangeRequestId id, long orderId, LocalDate requestedDeliveryDate,
                              RequestStatus status, LocalDateTime requestedAt, LocalDateTime decidedAt) {
        this.id = id;
        this.orderId = orderId;
        this.requestedDeliveryDate = requestedDeliveryDate;
        this.status = status;
        this.requestedAt = requestedAt;
        this.decidedAt = decidedAt;
    }

    /** 申し込む。申込中の申込を作る。 */
    public static DateChangeRequest request(long orderId, LocalDate requestedDeliveryDate,
                                            LocalDateTime requestedAt) {
        if (orderId < 1) {
            throw new DomainViolation("orderId", "受注を指定してください");
        }
        if (requestedDeliveryDate == null) {
            throw new DomainViolation("deliveryDate", "届け日を入力してください");
        }
        if (requestedAt == null) {
            throw new DomainViolation("requestedAt", "申し込んだ日時は必須です");
        }
        return new DateChangeRequest(null, orderId, requestedDeliveryDate, RequestStatus.REQUESTED, requestedAt,
                null);
    }

    /** 保存された申込を復元する。 */
    public static DateChangeRequest restore(DateChangeRequestId id, long orderId, LocalDate requestedDeliveryDate,
                                            RequestStatus status, LocalDateTime requestedAt,
                                            LocalDateTime decidedAt) {
        return new DateChangeRequest(id, orderId, requestedDeliveryDate, status, requestedAt, decidedAt);
    }

    /** 採番された ID を持つ申込を返す。 */
    public DateChangeRequest withId(DateChangeRequestId newId) {
        return new DateChangeRequest(newId, orderId, requestedDeliveryDate, status, requestedAt, decidedAt);
    }

    /** 確定する。申込中のときだけ。 */
    public DateChangeRequest confirm(LocalDateTime decidedAt) {
        return decide(RequestStatus.CONFIRMED, decidedAt);
    }

    /** 不可にする。申込中のときだけ。 */
    public DateChangeRequest reject(LocalDateTime decidedAt) {
        return decide(RequestStatus.REJECTED, decidedAt);
    }

    private DateChangeRequest decide(RequestStatus next, LocalDateTime at) {
        if (status != RequestStatus.REQUESTED) {
            throw new DomainViolation("status", "この申込は判断済み（" + status.label() + "）です");
        }
        if (at == null) {
            throw new DomainViolation("decidedAt", "判断した日時は必須です");
        }
        return new DateChangeRequest(id, orderId, requestedDeliveryDate, next, requestedAt, at);
    }

    /** 確定か不可の判断が済んでいるか。 */
    public boolean isDecided() {
        return status != RequestStatus.REQUESTED;
    }

    public DateChangeRequestId id() {
        return id;
    }

    public long orderId() {
        return orderId;
    }

    public LocalDate requestedDeliveryDate() {
        return requestedDeliveryDate;
    }

    public RequestStatus status() {
        return status;
    }

    public LocalDateTime requestedAt() {
        return requestedAt;
    }

    public LocalDateTime decidedAt() {
        return decidedAt;
    }

    @Override
    public String toString() {
        return "DateChangeRequest{orderId=" + orderId + ", requestedDeliveryDate=" + requestedDeliveryDate
                + ", status=" + status + '}';
    }
}
