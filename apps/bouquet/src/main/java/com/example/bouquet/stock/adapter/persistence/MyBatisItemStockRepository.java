package com.example.bouquet.stock.adapter.persistence;

import com.example.bouquet.stock.domain.model.disposal.Disposal;
import com.example.bouquet.stock.domain.model.expectedarrival.ExpectedArrival;
import com.example.bouquet.stock.domain.model.itemstock.ItemStock;
import com.example.bouquet.stock.domain.model.itemstock.ItemStockId;
import com.example.bouquet.stock.domain.model.itemstock.ItemStockRepository;
import com.example.bouquet.stock.domain.model.lot.Lot;
import com.example.bouquet.stock.domain.model.reservation.Reservation;
import org.jmolecules.architecture.hexagonal.SecondaryAdapter;
import org.springframework.stereotype.Repository;

import java.util.Set;
import java.util.stream.Collectors;

/**
 * 単品の在庫計画リポジトリの MyBatis 実装
 *
 * <p>{@link #lock} は、単品の行を {@code SELECT ... FOR UPDATE} でロックする。保存は、集約の状態と DB の差分を反映する。
 * ロットと廃棄は追記と数量の更新だけで、削除しない。
 */
@Repository
@SecondaryAdapter
public class MyBatisItemStockRepository implements ItemStockRepository {

    private final ItemStockMapper mapper;

    public MyBatisItemStockRepository(ItemStockMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public ItemStock lock(ItemStockId id) {
        mapper.insertIfAbsent(id.value());
        Long version = mapper.lockVersion(id.value());
        return read(id, version);
    }

    @Override
    public ItemStock load(ItemStockId id) {
        Long version = mapper.selectVersion(id.value());
        return read(id, version == null ? 0 : version);
    }

    private ItemStock read(ItemStockId id, long version) {
        long itemId = id.value();
        return ItemStock.restore(id, version, mapper.selectLots(itemId), mapper.selectExpectedArrivals(itemId),
                mapper.selectReservations(itemId), mapper.selectDisposals(itemId));
    }

    @Override
    public void save(ItemStock stock) {
        long itemId = stock.id().value();
        saveLots(itemId, stock);
        saveExpectedArrivals(itemId, stock);
        saveReservations(itemId, stock);
        saveDisposals(itemId, stock);
        mapper.bumpVersion(itemId);
    }

    private void saveLots(long itemId, ItemStock stock) {
        var saved = mapper.selectLots(itemId).stream().collect(Collectors.toMap(Lot::id, lot -> lot));
        for (Lot lot : stock.lots()) {
            if (lot.id() == null) {
                mapper.insertLot(itemId, lot.arrivalDate(), lot.expiryDate(), lot.quantity());
            } else if (saved.get(lot.id()).quantity() != lot.quantity()) {
                mapper.updateLotQuantity(lot.id(), lot.quantity());
            }
        }
    }

    private void saveExpectedArrivals(long itemId, ItemStock stock) {
        Set<Long> savedIds = mapper.selectExpectedArrivals(itemId).stream()
                .map(ExpectedArrival::purchaseOrderId).collect(Collectors.toSet());
        Set<Long> currentIds = stock.expectedArrivals().stream()
                .map(ExpectedArrival::purchaseOrderId).collect(Collectors.toSet());
        savedIds.stream().filter(id -> !currentIds.contains(id)).forEach(mapper::deleteExpectedArrival);
        for (ExpectedArrival e : stock.expectedArrivals()) {
            if (!savedIds.contains(e.purchaseOrderId())) {
                mapper.insertExpectedArrival(itemId, e.purchaseOrderId(), e.expectedDate(), e.quantity(),
                        e.shelfLifeDays());
            }
        }
    }

    private void saveReservations(long itemId, ItemStock stock) {
        var saved = mapper.selectReservations(itemId).stream()
                .collect(Collectors.toMap(Reservation::orderId, r -> r));
        Set<Long> currentIds = stock.reservations().stream().map(Reservation::orderId).collect(Collectors.toSet());
        saved.keySet().stream().filter(id -> !currentIds.contains(id))
                .forEach(orderId -> mapper.deleteReservation(itemId, orderId));
        for (Reservation r : stock.reservations()) {
            Reservation before = saved.get(r.orderId());
            if (before == null) {
                mapper.insertReservation(itemId, r.orderId(), r.shipDate(), r.quantity());
            } else if (!before.shipDate().equals(r.shipDate())) {
                mapper.updateReservationShipDate(itemId, r.orderId(), r.shipDate());
            }
        }
    }

    private void saveDisposals(long itemId, ItemStock stock) {
        for (Disposal d : stock.disposals()) {
            if (d.id() == null) {
                mapper.insertDisposal(itemId, d.lotId(), d.quantity(), d.reason().name(), d.note(), d.disposedDate());
            }
        }
    }
}
