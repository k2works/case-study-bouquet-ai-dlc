package com.example.bouquet.catalog.adapter.persistence;

import com.example.bouquet.catalog.domain.model.supplier.Supplier;
import com.example.bouquet.catalog.domain.model.supplier.SupplierId;
import com.example.bouquet.catalog.domain.model.supplier.SupplierName;
import com.example.bouquet.catalog.domain.model.supplier.SupplierRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import org.jmolecules.architecture.hexagonal.SecondaryAdapter;

/**
 * 仕入先リポジトリの MyBatis 実装
 */
@Repository
@SecondaryAdapter
public class MyBatisSupplierRepository implements SupplierRepository {

    private final SupplierMapper mapper;

    public MyBatisSupplierRepository(SupplierMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public Supplier save(Supplier supplier) {
        SupplierRow row = new SupplierRow();
        row.setName(supplier.name().value());
        row.setContact(supplier.contact());
        mapper.insert(row);
        return supplier.withId(new SupplierId(row.getSupplierId()));
    }

    @Override
    public Optional<Supplier> findById(SupplierId id) {
        return Optional.ofNullable(mapper.selectById(id.value())).map(MyBatisSupplierRepository::toDomain);
    }

    @Override
    public List<Supplier> findAll() {
        return mapper.selectAll().stream().map(MyBatisSupplierRepository::toDomain).toList();
    }

    private static Supplier toDomain(SupplierRow row) {
        return new Supplier(new SupplierId(row.getSupplierId()), new SupplierName(row.getName()), row.getContact());
    }
}
