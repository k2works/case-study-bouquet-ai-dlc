package com.example.bouquet.catalog.domain.model.item;

import java.util.List;

/**
 * 単品リポジトリ
 *
 * <p>ドメインが定義するポート。実装は永続化のアダプターが持つ。
 */
public interface ItemRepository {

    Item save(Item item);

    /** 前後の空白を除いた単品名で、同じ名前の単品があるかを返す。 */
    boolean existsByName(String name);

    boolean existsById(ItemId id);

    List<Item> findAll();
}
