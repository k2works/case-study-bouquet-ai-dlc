package com.example.bouquet.order.adapter.persistence;

import com.example.bouquet.order.domain.model.order.Destination;
import com.example.bouquet.order.domain.model.order.Order;
import com.example.bouquet.order.domain.model.order.OrderId;
import com.example.bouquet.order.domain.model.order.OrderRepository;
import com.example.bouquet.order.domain.model.order.OrderSearch;
import com.example.bouquet.order.domain.model.order.OrderStatus;
import com.example.bouquet.order.domain.model.order.OrderedLine;
import org.jmolecules.architecture.hexagonal.SecondaryAdapter;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** 受注リポジトリの MyBatis 実装。受注 ID はシーケンスで先に採番する。 */
@Repository
@SecondaryAdapter
public class MyBatisOrderRepository implements OrderRepository {

    private final OrderMapper mapper;

    public MyBatisOrderRepository(OrderMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public OrderId nextId() {
        return new OrderId(mapper.nextId());
    }

    @Override
    public void save(Order order) {
        OrderRow row = new OrderRow();
        row.setOrderId(order.id().value());
        row.setOrderKey(order.orderKey());
        row.setCustomerId(order.customerId());
        row.setProductId(order.productId());
        row.setProductName(order.productName());
        row.setPrice(order.price());
        row.setDestinationName(order.destination().name());
        row.setDestinationAddress(order.destination().address());
        row.setDestinationPhone(order.destination().phone());
        row.setDeliveryDate(order.deliveryDate());
        row.setShipDate(order.shipDate());
        row.setMessage(order.message());
        row.setStatus(order.status().name());
        row.setChangeCount(order.changeCount());
        row.setOrderedAt(order.orderedAt());
        try {
            mapper.insert(row);
        } catch (DuplicateKeyException e) {
            throw new DuplicateOrderKey(order.orderKey());
        }
        for (OrderedLine line : order.lines()) {
            mapper.insertLine(order.id().value(), line.itemId(), line.quantity());
        }
    }

    @Override
    public Optional<Order> findById(OrderId id) {
        return Optional.ofNullable(mapper.selectById(id.value())).map(this::toDomain);
    }

    @Override
    public Optional<Order> findByOrderKey(String orderKey) {
        return Optional.ofNullable(mapper.selectByOrderKey(orderKey)).map(this::toDomain);
    }

    @Override
    public List<Order> findAll() {
        return mapper.selectAll().stream().map(this::toDomain).toList();
    }

    @Override
    public int countShippedOn(LocalDate shipDate) {
        return mapper.countShippedOn(shipDate);
    }

    @Override
    public List<Order> search(OrderSearch search) {
        return mapper.search(search.shipDateFrom(), search.shipDateTo(), search.deliveryDateFrom(),
                search.deliveryDateTo(), search.status() == null ? null : search.status().name())
                .stream().map(this::toDomain).toList();
    }

    @Override
    public List<Order> findByCustomerId(long customerId) {
        return mapper.selectByCustomerId(customerId).stream().map(this::toDomain).toList();
    }

    @Override
    public boolean markShipped(OrderId id) {
        return mapper.markShipped(id.value()) == 1;
    }

    @Override
    public boolean applyDeliveryDateChange(Order before, Order after) {
        return mapper.updateDeliveryDate(before.id().value(), after.deliveryDate(), after.shipDate(),
                before.changeCount(), before.version()) == 1;
    }

    @Override
    public List<Order> findOrderedByShipDateUpTo(LocalDate date) {
        return mapper.selectOrderedByShipDateUpTo(date).stream().map(this::toDomain).toList();
    }

    private Order toDomain(OrderRow row) {
        List<OrderedLine> lines = mapper.selectLines(row.getOrderId()).stream()
                .map(l -> new OrderedLine(l.getItemId(), l.getQuantity())).toList();
        return Order.restore(new OrderId(row.getOrderId()), row.getOrderKey(), row.getCustomerId(),
                row.getProductId(), row.getProductName(), row.getPrice(), lines,
                new Destination(row.getDestinationName(), row.getDestinationAddress(), row.getDestinationPhone()),
                row.getDeliveryDate(), row.getMessage(), OrderStatus.valueOf(row.getStatus()), row.getChangeCount(),
                row.getOrderedAt(), row.getVersion());
    }
}
