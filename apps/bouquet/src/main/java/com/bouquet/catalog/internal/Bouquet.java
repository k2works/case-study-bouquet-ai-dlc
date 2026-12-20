package com.bouquet.catalog.internal;

import com.bouquet.catalog.SaleStatus;
import java.util.List;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.relational.core.mapping.MappedCollection;
import org.springframework.data.relational.core.mapping.Table;

/**
 * 得意先が選ぶ花束です。
 *
 * @param bouquetId 保存する前は null。登録した順に増える
 * @param price 税込みの円
 * @param revision 更新の回数。数え方は {@link Item} と同じ
 */
@Table(schema = "catalog", name = "bouquet")
record Bouquet(
    @Id Long bouquetId,
    String name,
    int price,
    SaleStatus saleStatus,
    @MappedCollection(idColumn = "bouquet_id", keyColumn = "line_no")
        List<BouquetComponent> composition,
    @Version int revision) {

  /** まだ保存していない花束を作ります。 */
  static Bouquet unsaved(
      String name, int price, SaleStatus saleStatus, List<BouquetComponent> composition) {
    return new Bouquet(null, name, price, saleStatus, composition, 0);
  }

  /** この内容で、保存済みの花束を置き換える形にします。 */
  Bouquet replacing(long savedId, int currentRevision) {
    return new Bouquet(savedId, name, price, saleStatus, composition, currentRevision);
  }
}
