package com.bouquet.catalog.internal;

import com.bouquet.catalog.SaleStatus;
import java.util.List;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.MappedCollection;
import org.springframework.data.relational.core.mapping.Table;

/**
 * 得意先が選ぶ花束です。
 *
 * @param bouquetId 保存する前は null。登録した順に増える
 * @param price 税込みの円
 */
@Table(schema = "catalog", name = "bouquet")
record Bouquet(
    @Id Long bouquetId,
    String name,
    int price,
    SaleStatus saleStatus,
    @MappedCollection(idColumn = "bouquet_id", keyColumn = "line_no")
        List<BouquetComponent> composition) {

  /** 販売中の花束を作ります（BR3.2）。 */
  static Bouquet onSale(String name, int price, List<BouquetComponent> composition) {
    return new Bouquet(null, name, price, SaleStatus.ON_SALE, composition);
  }
}
