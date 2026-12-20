package com.bouquet.catalog.screen;

import java.util.List;

/**
 * 花束の登録と修正の入力です。数も、入れられた文字のまま受け取ります。
 *
 * @param saleStatus 販売状態の名前。{@link com.bouquet.catalog.SaleStatus} のどれか
 * @param composition 画面の行の順。単品も数量も空の行は、ないものとして扱う
 */
public record BouquetRegistration(
    String name, String price, String saleStatus, List<Line> composition) {

  public BouquetRegistration {
    composition = List.copyOf(composition);
  }

  /** 使う単品と数量の 1 行です。 */
  public record Line(String itemId, String quantity) {}
}
