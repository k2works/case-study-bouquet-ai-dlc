package com.example.bouquet.datechange.adapter.persistence;

import com.example.bouquet.datechange.domain.model.request.DateChangeRequest;
import com.example.bouquet.datechange.domain.model.request.DateChangeRequestId;
import com.example.bouquet.datechange.domain.model.request.DateChangeRequestRepository;
import com.example.bouquet.datechange.domain.model.request.RequestStatus;
import org.jmolecules.architecture.hexagonal.SecondaryAdapter;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * 届け日変更の申込リポジトリの MyBatis 実装
 *
 * <p>同じ受注の申込中は 1 件まで。二重の保存は、{@code open_order_id} の UNIQUE 制約で拒まれ、
 * {@link OpenRequestExists} になる。
 */
@Repository
@SecondaryAdapter
public class MyBatisDateChangeRequestRepository implements DateChangeRequestRepository {

    private final DateChangeRequestMapper mapper;

    public MyBatisDateChangeRequestRepository(DateChangeRequestMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public DateChangeRequest save(DateChangeRequest request) {
        DateChangeRequestRow row = new DateChangeRequestRow();
        row.setOrderId(request.orderId());
        row.setRequestedDeliveryDate(request.requestedDeliveryDate());
        row.setStatus(request.status().name());
        row.setRequestedAt(request.requestedAt());
        try {
            mapper.insert(row);
        } catch (DuplicateKeyException e) {
            throw new OpenRequestExists(request.orderId());
        }
        return request.withId(new DateChangeRequestId(row.getRequestId()));
    }

    @Override
    public Optional<DateChangeRequest> findById(DateChangeRequestId id) {
        return Optional.ofNullable(mapper.selectById(id.value())).map(this::toDomain);
    }

    @Override
    public Optional<DateChangeRequest> findByIdForUpdate(DateChangeRequestId id) {
        return Optional.ofNullable(mapper.selectByIdForUpdate(id.value())).map(this::toDomain);
    }

    @Override
    public Optional<DateChangeRequest> findOpenByOrderId(long orderId) {
        return Optional.ofNullable(mapper.selectOpenByOrderId(orderId)).map(this::toDomain);
    }

    @Override
    public Optional<DateChangeRequest> findLatestByOrderId(long orderId) {
        return Optional.ofNullable(mapper.selectLatestByOrderId(orderId)).map(this::toDomain);
    }

    @Override
    public List<DateChangeRequest> findOpen() {
        return mapper.selectOpen().stream().map(this::toDomain).toList();
    }

    @Override
    public boolean decide(DateChangeRequest decided) {
        return mapper.decide(decided.id().value(), decided.status().name(), decided.decidedAt()) == 1;
    }

    private DateChangeRequest toDomain(DateChangeRequestRow row) {
        return DateChangeRequest.restore(new DateChangeRequestId(row.getRequestId()), row.getOrderId(),
                row.getRequestedDeliveryDate(), RequestStatus.valueOf(row.getStatus()), row.getRequestedAt(),
                row.getDecidedAt());
    }
}
