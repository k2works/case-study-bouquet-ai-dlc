package com.example.bouquet.shipping.adapter.persistence;

import com.example.bouquet.shipping.domain.model.shipment.Shipment;
import com.example.bouquet.shipping.domain.model.shipment.ShipmentId;
import com.example.bouquet.shipping.domain.model.shipment.ShipmentRepository;
import org.jmolecules.architecture.hexagonal.SecondaryAdapter;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * 出荷リポジトリの MyBatis 実装
 *
 * <p>受注 1 件につき出荷は 1 件。二重の保存は、{@code order_id} の UNIQUE 制約で拒まれ、{@link DuplicateShipment} になる。
 */
@Repository
@SecondaryAdapter
public class MyBatisShipmentRepository implements ShipmentRepository {

    private final ShipmentMapper mapper;

    public MyBatisShipmentRepository(ShipmentMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public Shipment save(Shipment shipment) {
        ShipmentRow row = new ShipmentRow();
        row.setOrderId(shipment.orderId());
        row.setShipDate(shipment.shipDate());
        row.setShippedAt(shipment.shippedAt());
        try {
            mapper.insert(row);
        } catch (DuplicateKeyException e) {
            throw new DuplicateShipment(shipment.orderId());
        }
        return shipment.withId(new ShipmentId(row.getShipmentId()));
    }

    @Override
    public Optional<Shipment> findByOrderId(long orderId) {
        return Optional.ofNullable(mapper.selectByOrderId(orderId)).map(row -> Shipment.restore(
                new ShipmentId(row.getShipmentId()), row.getOrderId(), row.getShipDate(), row.getShippedAt()));
    }
}
