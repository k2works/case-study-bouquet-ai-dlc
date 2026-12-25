package com.example.bouquet.catalog.domain.model.supplier;

import java.util.List;
import java.util.Optional;

/**
 * 仕入先リポジトリ
 *
 * <p>ドメインが定義するポート。実装は永続化のアダプターが持つ。
 */
public interface SupplierRepository {

    Supplier save(Supplier supplier);

    Optional<Supplier> findById(SupplierId id);

    List<Supplier> findAll();
}
