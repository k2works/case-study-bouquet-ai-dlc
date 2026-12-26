package com.bouquet.catalog;

import java.util.List;
import org.springframework.modulith.NamedInterface;

/**
 * 花束の今の内容です（契約 C3 の bouquetSnapshot）。
 *
 * @param price 税込みの円
 * @param composition 登録した行の順
 */
@NamedInterface({"screen", "parts"})
public record BouquetSnapshot(
    long bouquetId, String name, int price, SaleStatus saleStatus, List<Component> composition) {

  public BouquetSnapshot {
    composition = List.copyOf(composition);
  }

  /** 花束に使う単品と数量です。 */
  public record Component(long itemId, String itemName, int quantity) {}
}
