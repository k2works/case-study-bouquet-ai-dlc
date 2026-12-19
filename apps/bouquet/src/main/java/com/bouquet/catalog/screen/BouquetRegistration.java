package com.bouquet.catalog.screen;

import java.util.List;

/** 花束の登録の入力です。数も、入れられた文字のまま受け取ります。 */
public record BouquetRegistration(String name, String price, List<Line> composition) {

  public BouquetRegistration {
    composition = List.copyOf(composition);
  }

  /** 使う単品と数量の 1 行です。 */
  public record Line(String itemId, String quantity) {}
}
