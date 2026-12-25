package com.example.bouquet.catalog.domain.model.product;

import java.util.List;

/**
 * 商品リポジトリ
 *
 * <p>ドメインが定義するポート。実装は永続化のアダプターが持つ。
 */
public interface ProductRepository {

    Product save(Product product);

    List<Product> findAll();
}
