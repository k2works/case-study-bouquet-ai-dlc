package com.bouquet.catalog.internal;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.Repository;

/** 単品の読み書きです。 */
interface ItemRepository extends Repository<Item, Long> {

  Item save(Item item);

  Optional<Item> findById(long itemId);

  /** 登録した順に、すべての単品を読みます（BR3.1）。 */
  List<Item> findAllByOrderByItemId();

  List<Item> findAllByItemIdIn(Collection<Long> itemIds);

  /** 同じ名前の単品の番号です（BR13.2）。 */
  @Query("select item_id from catalog.item where name = :name")
  Optional<Long> findIdByName(String name);
}
