package com.bouquet.catalog.internal;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.repository.Repository;

/** 単品の読み書きです。 */
interface ItemRepository extends Repository<Item, Long> {

  Item save(Item item);

  Optional<Item> findById(long itemId);

  /** 登録した順に、すべての単品を読みます（BR3.1）。 */
  List<Item> findAllByOrderByItemId();

  List<Item> findAllByItemIdIn(Collection<Long> itemIds);
}
