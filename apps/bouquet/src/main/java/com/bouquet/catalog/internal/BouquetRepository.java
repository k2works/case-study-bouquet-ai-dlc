package com.bouquet.catalog.internal;

import com.bouquet.catalog.SaleStatus;
import java.util.Optional;
import org.springframework.data.jdbc.repository.query.Modifying;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.Repository;

/** 花束の保存です。一覧を読むときは {@link CatalogReader} を使います。 */
interface BouquetRepository extends Repository<Bouquet, Long> {

  Bouquet save(Bouquet bouquet);

  /** 同じ名前の花束の番号です。販売停止の花束も含みます（BR14.4）。 */
  @Query("select bouquet_id from catalog.bouquet where name = :name")
  Optional<Long> findIdByName(String name);

  /** 販売状態と更新の回数だけを変えます（BR15.1）。 */
  @Modifying
  @Query(
      """
      update catalog.bouquet set sale_status = :saleStatus, revision = revision + 1
      where bouquet_id = :bouquetId
      """)
  void changeSaleStatus(long bouquetId, SaleStatus saleStatus);
}
