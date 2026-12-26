package com.example.bouquet.catalog.domain.model.item;

import java.util.List;
import org.jmolecules.ddd.annotation.Repository;
import org.jmolecules.architecture.hexagonal.SecondaryPort;

/**
 * 単品リポジトリ
 *
 * <p>ドメインが定義するポート。実装は永続化のアダプターが持つ。
 */
@Repository
@SecondaryPort
public interface ItemRepository {

    Item save(Item item);

    /** 前後の空白を除いた単品名で、同じ名前の単品があるかを返す。 */
    boolean existsByName(String name);

    /** 登録済みの単品の属性を更新する（ID は変わらない）。 */
    Item update(Item item);

    /** 前後の空白を除いた単品名で、自分自身（self）を除いて、同じ名前の単品があるかを返す。 */
    boolean existsByNameExcluding(String name, ItemId self);

    boolean existsById(ItemId id);

    java.util.Optional<Item> findById(ItemId id);

    List<Item> findAll();
}
