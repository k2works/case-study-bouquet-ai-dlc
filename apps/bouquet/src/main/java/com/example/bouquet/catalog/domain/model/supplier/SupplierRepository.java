package com.example.bouquet.catalog.domain.model.supplier;

import java.util.List;
import java.util.Optional;
import org.jmolecules.ddd.annotation.Repository;
import org.jmolecules.architecture.hexagonal.SecondaryPort;

/**
 * 仕入先リポジトリ
 *
 * <p>ドメインが定義するポート。実装は永続化のアダプターが持つ。
 */
@Repository
@SecondaryPort
public interface SupplierRepository {

    Supplier save(Supplier supplier);

    Optional<Supplier> findById(SupplierId id);

    List<Supplier> findAll();
}
