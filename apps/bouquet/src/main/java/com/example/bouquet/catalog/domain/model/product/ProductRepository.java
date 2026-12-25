package com.example.bouquet.catalog.domain.model.product;

import java.util.List;
import org.jmolecules.ddd.annotation.Repository;
import org.jmolecules.architecture.hexagonal.SecondaryPort;

/**
 * 商品リポジトリ
 *
 * <p>ドメインが定義するポート。実装は永続化のアダプターが持つ。
 */
@Repository
@SecondaryPort
public interface ProductRepository {

    Product save(Product product);

    List<Product> findAll();
}
