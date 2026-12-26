package com.bouquet.catalog.internal;

import org.springframework.data.repository.Repository;

/** 花束の保存です。一覧を読むときは {@link CatalogReader} を使います。 */
interface BouquetRepository extends Repository<Bouquet, Long> {

  Bouquet save(Bouquet bouquet);
}
