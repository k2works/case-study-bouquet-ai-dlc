package com.example.bouquet.procurement.adapter.persistence;

import com.example.bouquet.procurement.domain.model.purchaseorder.Arrival;
import com.example.bouquet.procurement.domain.model.purchaseorder.OrderStatus;
import com.example.bouquet.procurement.domain.model.purchaseorder.PurchaseOrder;
import com.example.bouquet.procurement.domain.model.purchaseorder.PurchaseOrderId;
import com.example.bouquet.procurement.domain.model.purchaseorder.PurchaseOrderRepository;
import org.jmolecules.architecture.hexagonal.SecondaryAdapter;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * 発注リポジトリの MyBatis 実装
 *
 * <p>入荷の登録の前に、{@code SELECT ... FOR UPDATE} で行をロックする。更新は、バージョンで楽観ロックの確認もする。
 */
@Repository
@SecondaryAdapter
public class MyBatisPurchaseOrderRepository implements PurchaseOrderRepository {

    private final PurchaseOrderMapper mapper;

    public MyBatisPurchaseOrderRepository(PurchaseOrderMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public PurchaseOrder save(PurchaseOrder order) {
        PurchaseOrderRow row = new PurchaseOrderRow();
        row.setItemId(order.itemId());
        row.setSupplierId(order.supplierId());
        row.setQuantity(order.quantity());
        row.setOrderedDate(order.orderedDate());
        row.setExpectedDate(order.expectedDate());
        row.setStatus(order.status().name());
        mapper.insert(row);
        return order.withId(new PurchaseOrderId(row.getPurchaseOrderId()));
    }

    @Override
    public void update(PurchaseOrder order) {
        long id = order.id().value();
        if (mapper.updateStatus(id, order.status().name(), order.version()) != 1) {
            throw new OptimisticLockingFailureException("発注が同時に更新されました: " + id);
        }
        order.arrival().ifPresent(a -> mapper.insertArrival(id, a.arrivalDate(), a.quantity(), a.difference(),
                a.note()));
    }

    @Override
    public Optional<PurchaseOrder> findById(PurchaseOrderId id) {
        return Optional.ofNullable(mapper.selectById(id.value())).map(MyBatisPurchaseOrderRepository::toDomain);
    }

    @Override
    public Optional<PurchaseOrder> findByIdForUpdate(PurchaseOrderId id) {
        if (mapper.lock(id.value()) == null) {
            return Optional.empty();
        }
        return findById(id);
    }

    @Override
    public List<PurchaseOrder> findAll() {
        return mapper.selectAll().stream().map(MyBatisPurchaseOrderRepository::toDomain).toList();
    }

    private static PurchaseOrder toDomain(PurchaseOrderRow row) {
        Arrival arrival = row.getArrivalId() == null ? null
                : new Arrival(row.getArrivalDate(), row.getArrivalQuantity(), row.getDifference(), row.getNote());
        return PurchaseOrder.restore(new PurchaseOrderId(row.getPurchaseOrderId()), row.getItemId(),
                row.getSupplierId(), row.getQuantity(), row.getOrderedDate(), row.getExpectedDate(),
                OrderStatus.valueOf(row.getStatus()), row.getVersion(), arrival);
    }
}
