package com.example.bouquet.catalog.adapter.persistence;

import com.example.bouquet.catalog.domain.model.item.Item;
import com.example.bouquet.catalog.domain.model.item.ItemId;
import com.example.bouquet.catalog.domain.model.item.ItemName;
import com.example.bouquet.catalog.domain.model.item.ItemRepository;
import com.example.bouquet.catalog.domain.model.item.LeadTimeDays;
import com.example.bouquet.catalog.domain.model.item.PurchaseUnit;
import com.example.bouquet.catalog.domain.model.item.ShelfLifeDays;
import com.example.bouquet.catalog.domain.model.supplier.SupplierId;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.stereotype.Repository;

import java.util.List;
import org.jmolecules.architecture.hexagonal.SecondaryAdapter;

/**
 * 単品リポジトリの MyBatis 実装
 */
@Repository
@SecondaryAdapter
public class MyBatisItemRepository implements ItemRepository {

    private final ItemMapper mapper;

    public MyBatisItemRepository(ItemMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public Item save(Item item) {
        ItemRow row = new ItemRow();
        row.setName(item.name().value());
        row.setShelfLifeDays(item.shelfLifeDays().value());
        row.setPurchaseUnit(item.purchaseUnit().value());
        row.setLeadTimeDays(item.leadTimeDays().value());
        row.setSupplierId(item.supplierId().value());
        mapper.insert(row);
        return item.withId(new ItemId(row.getItemId()));
    }

    @Override
    public Item update(Item item) {
        ItemRow row = new ItemRow();
        row.setItemId(item.id().value());
        row.setName(item.name().value());
        row.setShelfLifeDays(item.shelfLifeDays().value());
        row.setPurchaseUnit(item.purchaseUnit().value());
        row.setLeadTimeDays(item.leadTimeDays().value());
        row.setSupplierId(item.supplierId().value());
        if (mapper.update(row) == 0) {
            throw new EmptyResultDataAccessException("更新する単品が見つかりません: " + item.id().value(), 1);
        }
        return item;
    }

    @Override
    public boolean existsByNameExcluding(String name, ItemId self) {
        return mapper.countByNameExcluding(name == null ? "" : name.strip(), self.value()) > 0;
    }

    @Override
    public boolean existsByName(String name) {
        return mapper.countByName(name == null ? "" : name.strip()) > 0;
    }

    @Override
    public boolean existsById(ItemId id) {
        return mapper.countById(id.value()) > 0;
    }

    @Override
    public java.util.Optional<Item> findById(ItemId id) {
        return java.util.Optional.ofNullable(mapper.selectById(id.value())).map(MyBatisItemRepository::toDomain);
    }

    @Override
    public List<Item> findAll() {
        return mapper.selectAll().stream().map(MyBatisItemRepository::toDomain).toList();
    }

    private static Item toDomain(ItemRow row) {
        return new Item(new ItemId(row.getItemId()), new ItemName(row.getName()),
                new ShelfLifeDays(row.getShelfLifeDays()), new PurchaseUnit(row.getPurchaseUnit()),
                new LeadTimeDays(row.getLeadTimeDays()), new SupplierId(row.getSupplierId()));
    }
}
